/*
 * 本棚の見せ方: 表示の形・分類・絞り込み・並べ替え
 *
 * 本が多い棚で探しやすく、見渡しやすくするためのもの。カードの中身と、本に対する操作は viewer-library.js が持つ。
 * - 表示の形・分類・並び順は表示設定に覚える (viewer-settings.js)。絞り込みは覚えない:
 *   次に開いたとき、隠れている本に気づけないため
 * - 分類の見出しを畳むと、その分類の本は描かない (描く枚数にも数えない)
 */
'use strict';

/** 表示の形。viewer.css の .library-grid[data-view] と合わせる */
const LIBRARY_VIEWS = ['cover', 'list'];

/** 表示の形を選んでいない人に、一覧を出す冊数。多い棚は最初から見渡せるようにする */
const LIBRARY_LIST_FROM = 100;

/** 分類。viewer.html の選択肢と合わせる */
const LIBRARY_GROUPS = ['none', 'creator', 'folder', 'site'];

/** 並び順。viewer.html の選択肢と合わせる */
const LIBRARY_SORTS = ['modified-desc', 'modified-asc', 'title', 'creator'];

/** 1 冊しか無い著者をまとめる分類の鍵。1 冊ごとに見出しを付けると、見出しばかりになる */
const LIBRARY_SINGLES = 'singles';

/** 畳んでいる分類の鍵 (分類の種類 + 鍵)。このページの間だけ覚える */
const libraryCollapsed = new Set();

/** 保存してある表示の設定。知らない値 (古い版・新しい版の設定) は既定にする */
function librarySetting(name, allowed)
{
	return allowed.includes(state.settings[name]) ? state.settings[name] : DEFAULT_SETTINGS[name];
}

/** 表示の形。選んでいなければ棚の冊数で決める */
function currentLibraryView()
{
	const view = librarySetting('libraryView', LIBRARY_VIEWS);
	return view || ((state.library && state.library.count >= LIBRARY_LIST_FROM) ? 'list' : 'cover');
}

/** 保存してある表示の設定を、欄と一覧の見た目に反映する (描き直しはしない) */
function syncLibraryViewInputs()
{
	const view = currentLibraryView();
	const group = librarySetting('libraryGroup', LIBRARY_GROUPS);
	for (const button of el.libraryViewToggle.children) button.setAttribute('aria-pressed', String(button.dataset.view === view));
	el.libraryGroup.value = group;
	el.librarySort.value = librarySetting('librarySort', LIBRARY_SORTS);
	el.libraryGrid.dataset.view = view;
	// 分類で分かっている著者・フォルダは、1 冊ごとに繰り返さない (viewer.css)
	el.libraryGrid.dataset.group = group;
}

function bindLibraryViewEvents()
{
	for (const [select, name] of [[el.libraryGroup, 'libraryGroup'], [el.librarySort, 'librarySort']]) {
		select.addEventListener('change', () => {
			state.settings[name] = select.value;
			saveSettings();
			syncLibraryViewInputs();
			renderLibrary();
		});
	}
	el.libraryViewToggle.addEventListener('click', event => {
		const button = event.target.closest('button[data-view]');
		if (!button) return;
		// 描いてあるカードはそのままで、見た目 (viewer.css) だけが変わる
		state.settings.libraryView = button.dataset.view;
		saveSettings();
		syncLibraryViewInputs();
	});
	el.libraryClear.addEventListener('click', () => {
		clearTimeout(libraryFilterTimer);
		el.libraryFilter.value = '';
		el.libraryKind.value = 'all';
		state.libraryShelf = -1;
		el.libraryShelfSelect.value = '-1';
		renderLibrary();
		el.libraryFilter.focus();
	});
	el.libraryKind.addEventListener('change', () => renderLibrary());

	el.libraryGroupAll.addEventListener('click', () => {
		// いま出ている分類に、ボタンの文字のとおりにする。押したときに数え直すと、描いた後に名前の欄を開け閉めしただけで
		// 文字と逆に動く
		const collapse = el.libraryGroupAll.dataset.action === 'collapse';
		for (const group of libraryItems.filter(item => item.group).map(item => item.group)) {
			if (!collapse) libraryCollapsed.delete(group.id);
			else if (!libraryGroupRenameForm(group.id)) libraryCollapsed.add(group.id);
		}
		// 先頭から描き直す。名前の欄を開いているときだけは、欄を残すほうで描く
		if (el.libraryGrid.querySelector('.book-rename-form')) renderLibraryKeepingView();
		else renderLibrary();
		el.libraryGrid.scrollTop = 0;
	});

	el.libraryGrid.addEventListener('click', event => {
		const toggle = event.target.closest('button.group-toggle');
		if (!toggle) return;
		const id = toggle.dataset.group;
		const opened = libraryCollapsed.delete(id);
		if (!opened) {
			// 名前を変えている本のある分類は畳まない (打ちかけの名前や、送信の結果が消える)
			const form = libraryGroupRenameForm(id);
			if (form) {
				form.querySelector('input').focus();
				return;
			}
			libraryCollapsed.add(id);
		}
		renderLibraryKeepingView(opened ? id : undefined);
		// 上に貼り付いた見出しで畳んだときは、その分類が画面の外へ出る。見える所へ戻す
		const again = el.libraryGrid.querySelector('.group-toggle[data-group="' + CSS.escape(id) + '"]');
		if (again) again.scrollIntoView({block: 'nearest'});
	});

	// 下まで来たら続きを描く。末尾の「さらに表示」は、一覧が窓に収まっていてスクロールできないときのため
	el.libraryGrid.addEventListener('scroll', () => {
		if (libraryShown >= libraryItems.length) return;
		const grid = el.libraryGrid;
		if (grid.scrollTop + grid.clientHeight > grid.scrollHeight - 600) appendLibraryCards(undefined, true);
	}, {passive: true});
}

/** その分類で開いている名前の欄。無ければ null */
function libraryGroupRenameForm(groupId)
{
	const item = libraryItems.find(i => i.group && i.group.id === groupId);
	if (!item) return null;
	const ids = new Set(item.group.books.map(book => book.id));
	return [...el.libraryGrid.querySelectorAll('.book-rename-form')]
		.find(form => ids.has(form.closest('.book-slot').dataset.bookId)) || null;
}

/** 絞り込みの語に使う形。全角と半角・大文字と小文字を区別しない */
function libraryFold(text)
{
	return text.normalize('NFKC').toLowerCase();
}

function libraryHaystack(book)
{
	return libraryFold([book.title, book.creator, book.fileName, book.subFolder].filter(Boolean).join('\n'));
}

/**
 * 新着があるか、利用者が見るべき状態の本か。更新の途中と、失敗・止めた本も残す
 * (取り終えた本だけが消え、失敗の理由は読める)
 */
function libraryNeedsAttention(book)
{
	const update = libraryUpdates.get(book.id);
	if (!update || update.state === 'done' || update.state === 'noUpdate') return false;
	return update.state !== 'checked' || update.newEpisodes > 0 || update.revisedEpisodes > 0;
}

/** 棚の選択と絞り込みに合う本。並べ替えも済ませる */
function matchedLibraryBooks(keepIds)
{
	let books = (state.library && state.library.books) ? state.library.books.slice() : [];
	if (state.libraryShelf >= 0) books = books.filter(book => book.shelf === state.libraryShelf);
	switch (el.libraryKind.value) {
	case 'web': books = books.filter(book => book.source); break;
	case 'local': books = books.filter(book => !book.source); break;
	// 名前を変えている間は、更新が終わっても外さない (打ちかけの名前が消える)
	case 'attention': books = books.filter(book => (keepIds && keepIds.has(book.id)) || libraryNeedsAttention(book)); break;
	}
	// 空白で区切った語を全部含む本 (「著者 書名」で探せる)
	const words = libraryFold(el.libraryFilter.value).split(/\s+/).filter(Boolean);
	if (words.length) {
		books = books.filter(book => {
			const haystack = libraryHaystack(book);
			return words.every(word => haystack.includes(word));
		});
	}
	return books.sort(compareLibraryBooks);
}

function compareLibraryBooks(a, b)
{
	switch (el.librarySort.value) {
	case 'modified-asc':
		return (a.modified || 0) - (b.modified || 0);
	case 'title':
		return libraryCollator.compare(a.title || a.fileName || '', b.title || b.fileName || '');
	case 'creator':
		// 著者が同じ本は書名で並べる (著者なしは末尾へ)
		if ((a.creator || '') !== (b.creator || '')) {
			if (!a.creator) return 1;
			if (!b.creator) return -1;
			return libraryCollator.compare(a.creator, b.creator);
		}
		return libraryCollator.compare(a.title || a.fileName || '', b.title || b.fileName || '');
	default:
		return (b.modified || 0) - (a.modified || 0);
	}
}

/**
 * 並べ替え済みの本を分類する。分類の中は並べ替えの順のまま
 * @return {Array<{id: string, label: string, books: Array}>} 分類しないときは空
 */
function libraryGroupsOf(books)
{
	const kind = el.libraryGroup.value;
	if (kind === 'none') return [];
	const groups = new Map();
	for (const book of books) {
		const [key, label] = libraryGroupKey(kind, book);
		if (!groups.has(key)) groups.set(key, {id: kind + ':' + key, key: key, label: label, books: []});
		groups.get(key).books.push(book);
	}
	const none = group => group.key === '';
	let list = [...groups.values()];
	if (kind === 'folder') {
		// 棚の順、その中はフォルダの名前の順
		return list.sort((a, b) => (a.books[0].shelf - b.books[0].shelf) || libraryCollator.compare(a.label, b.label));
	}
	// 著者なし・掲載元なしは末尾へ
	list.sort((a, b) => (none(a) - none(b)) || libraryCollator.compare(a.label, b.label));
	if (kind === 'creator') {
		const singles = list.filter(group => !none(group) && group.books.length === 1);
		if (singles.length > 1) {
			const alone = new Set(singles.map(group => group.books[0]));
			list = list.filter(group => !singles.includes(group));
			const merged = {id: kind + '/' + LIBRARY_SINGLES, key: LIBRARY_SINGLES, label: '1 冊だけの著者', mixed: true,
				books: books.filter(book => alone.has(book))};
			const last = list.findIndex(none);
			list.splice(last < 0 ? list.length : last, 0, merged);
		}
	}
	return list;
}

/** 本が入る分類の鍵と見出し */
function libraryGroupKey(kind, book)
{
	switch (kind) {
	case 'creator':
		return [book.creator || '', book.creator || '著者なし'];
	case 'folder': {
		const shelf = ((state.library && state.library.shelves) || [])[book.shelf];
		const name = [shelf ? shelf.name : '', book.subFolder].filter(Boolean).join('/');
		return [book.shelf + ':' + (book.subFolder || ''), '📁 ' + (name || 'フォルダ')];
	}
	default: {
		let host = '';
		try {
			if (book.source) host = new URL(book.source).hostname;
		} catch (e) { /* 読めない掲載元は、掲載元なしと同じに扱う */ }
		return [host, host || '手元の本 (掲載元なし)'];
	}
	}
}

/**
 * 描くものを上から順に並べる: 見出し {group} と本 {book}。畳んだ分類は見出しだけ。
 * 「すべて畳む」の出し入れもここで合わせる
 */
function buildLibraryItems(books, keepIds)
{
	const groups = libraryGroupsOf(books);
	// 名前の欄を開いている本が、冊数の変化で畳んだ分類へ移ることがある。そのときは開く
	const kept = group => !!keepIds && group.books.some(book => keepIds.has(book.id));
	for (const group of groups) if (kept(group)) libraryCollapsed.delete(group.id);
	el.libraryGrid.classList.toggle('grouped', groups.length > 0);
	el.libraryGrid.classList.toggle('has-folders', books.some(book => book.subFolder));
	el.libraryClear.hidden = !(el.libraryFilter.value.trim() || el.libraryKind.value !== 'all' || state.libraryShelf >= 0);
	el.libraryGroupAll.hidden = groups.length === 0;
	// 1 つでも開いていれば全部畳む。全部畳んであれば全部開く。名前の欄を開いている分類は畳まないので数えない
	// (畳んだ分類が 1 つも無ければ、開くものが無いので「すべて畳む」のまま)
	const collapse = groups.some(group => !libraryCollapsed.has(group.id) && !kept(group))
		|| !groups.some(group => libraryCollapsed.has(group.id));
	el.libraryGroupAll.dataset.action = collapse ? 'collapse' : 'expand';
	el.libraryGroupAll.textContent = collapse ? 'すべて畳む' : 'すべて開く';
	if (groups.length === 0) return books.map(book => ({book: book}));
	const items = [];
	for (const group of groups) {
		items.push({group: group});
		if (libraryCollapsed.has(group.id)) continue;
		for (const book of group.books) items.push({book: book});
	}
	return items;
}

/**
 * 分類 1 つの区画: 見出しと、本を入れる箱 (.book-cards)。見出しは区画の間、上に貼り付く (viewer.css)。
 * 見出しを押すと畳む・開く
 */
function libraryGroupSection(group)
{
	const open = !libraryCollapsed.has(group.id);
	const section = document.createElement('section');
	section.className = 'book-section';
	// 著者の違う本が混ざる分類では、著者の列を残す
	if (group.mixed) section.classList.add('mixed');
	if (!open) section.classList.add('folded');
	const head = document.createElement('h3');
	head.className = 'book-group';
	const toggle = document.createElement('button');
	toggle.type = 'button';
	toggle.className = 'group-toggle';
	toggle.dataset.group = group.id;
	toggle.setAttribute('aria-expanded', String(open));
	const label = document.createElement('span');
	label.className = 'label';
	label.textContent = group.label;
	const count = document.createElement('span');
	count.className = 'count';
	count.textContent = group.books.length + ' 冊';
	const attention = document.createElement('span');
	attention.className = 'attention';
	toggle.append(label, count, attention);
	head.appendChild(toggle);
	const cards = document.createElement('div');
	cards.className = 'book-cards';
	section.append(head, cards);
	paintGroupAttention(toggle, group);
	return section;
}

/** 見出しに、新着のある本・更新に失敗した本の冊数を添える (畳んだままでも見回れる) */
function paintGroupAttention(toggle, group)
{
	const count = group.books.filter(book => !libraryBookBusy(book.id) && libraryNeedsAttention(book)).length;
	toggle.querySelector('.attention').textContent = count ? '新着・要確認 ' + count + ' 冊' : '';
}

/** その本の状態が変わったので、入っている分類の見出しを塗り直す */
function refreshGroupAttention(bookId)
{
	const item = libraryItems.find(i => i.group && i.group.books.some(book => book.id === bookId));
	const toggle = item && el.libraryGrid.querySelector('.group-toggle[data-group="' + CSS.escape(item.group.id) + '"]');
	if (toggle) paintGroupAttention(toggle, item.group);
}

/** 表紙の無い本の色 (0〜5)。同じ著者の本は同じ色になる */
function libraryTone(book)
{
	let hash = 0;
	for (const char of (book.creator || book.title || book.fileName || '')) hash = (hash * 31 + char.codePointAt(0)) >>> 0;
	return hash % 6;
}

/** 1 冊も出ないときの文 */
function libraryEmptyMessage(total)
{
	if (total === 0) return 'この棚に EPUB がありません';
	if (el.libraryKind.value === 'attention' && ![...libraryUpdates.values()].some(update => update.state === 'checked')) {
		return '新着はまだ確かめていません (「新着を確かめる」を押すと、新着のある本がここに出ます)';
	}
	return '絞り込みに一致する本がありません';
}
