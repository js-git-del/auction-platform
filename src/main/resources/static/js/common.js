/* 모든 화면이 함께 쓰는 도구: 로그인 상태, API 호출, 표시 형식, 상단 메뉴 */
(function () {
  const TOKEN_KEY = 'auction.token';
  const USER_KEY = 'auction.user';
  const App = (window.App = {});

  // ---------- 저장소 (브라우저 설정에 따라 막힐 수 있어 try/catch) ----------
  function read(key) { try { return localStorage.getItem(key); } catch (e) { return null; } }
  function write(key, v) { try { localStorage.setItem(key, v); } catch (e) { /* 무시 */ } }
  function remove(key) { try { localStorage.removeItem(key); } catch (e) { /* 무시 */ } }

  // ---------- DOM 도구: 사용자가 쓴 글은 항상 textContent로만 넣는다 (XSS 방지) ----------
  App.el = function (tag, attrs, ...kids) {
    const e = document.createElement(tag);
    for (const [k, v] of Object.entries(attrs || {})) {
      if (v === null || v === undefined || v === false) continue;
      if (k === 'class') e.className = v;
      else if (k === 'text') e.textContent = v;
      else if (k.startsWith('on')) e[k] = v;
      else e.setAttribute(k, v);
    }
    for (const kid of kids) if (kid) e.append(kid);
    return e;
  };
  App.$ = (id) => document.getElementById(id);

  // ---------- 로그인 상태 ----------
  function jwtExp(token) {
    try {
      const b64 = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
      return JSON.parse(atob(b64)).exp || null;
    } catch (e) { return null; }
  }
  App.getToken = function () {
    const t = read(TOKEN_KEY);
    if (!t) return null;
    const exp = jwtExp(t);
    if (exp && exp * 1000 < Date.now()) { App.logout(); return null; }   // 만료된 토큰은 버린다
    return t;
  };
  App.getUser = function () { return App.getToken() ? read(USER_KEY) : null; };
  App.setSession = function (token, username) { write(TOKEN_KEY, token); write(USER_KEY, username); };
  App.logout = function () { remove(TOKEN_KEY); remove(USER_KEY); };
  App.mask = (name) => (name ? name.charAt(0) + '**' : name);   // 서버 MaskingUtil과 같은 규칙

  /** 로그인이 필요한 화면에서 호출. 로그인 후 원래 화면으로 돌아오게 한다. */
  App.requireLogin = function () {
    if (App.getToken()) return true;
    const here = location.pathname.split('/').pop() + location.search;
    location.replace('login.html?next=' + encodeURIComponent(here));
    return false;
  };
  /** next 값은 같은 사이트의 우리 화면만 허용한다 (외부 주소로 보내는 공격 방지) */
  App.safeNext = function (next) {
    return /^(index|new|auction)\.html(\?[\w=&-]*)?$/.test(next || '') ? next : 'index.html';
  };

  // ---------- API ----------
  App.api = async function (path, options) {
    const opt = options || {};
    const headers = {};
    const token = App.getToken();
    if (token) headers.Authorization = 'Bearer ' + token;
    if (opt.body !== undefined) headers['Content-Type'] = 'application/json';
    let res;
    try {
      res = await fetch(path, { method: opt.method || 'GET', headers, body: opt.body !== undefined ? JSON.stringify(opt.body) : undefined });
    } catch (e) {
      throw new Error('서버에 연결할 수 없어요. 잠시 후 다시 시도해 주세요.');
    }
    const text = await res.text();
    let data = null;
    try { data = text ? JSON.parse(text) : null; } catch (e) { /* JSON이 아니면 무시 */ }
    if (!res.ok) {
      if (res.status === 401 && token) {          // 로그인 도중 토큰이 만료된 경우
        App.logout();
        throw new Error('로그인이 만료됐어요. 다시 로그인해 주세요.');
      }
      throw new Error(App.friendly((data && data.message) || '요청을 처리하지 못했어요.'));
    }
    return data;
  };

  // ---------- 표시 형식 ----------
  App.won = (n) => Number(n).toLocaleString('ko-KR') + '원';
  App.statusLabel = { SCHEDULED: '시작 전', ONGOING: '진행 중', ENDED: '종료' };
  /** 서버 메시지 속 큰 숫자에 쉼표를 붙이고, 영어 검증 메시지는 알아듣기 쉽게 바꾼다 */
  App.friendly = function (msg) {
    return String(msg)
      .replace(/(\d{4,})원/g, (m, n) => Number(n).toLocaleString('ko-KR') + '원')
      .replace(/^username: .*/, '아이디는 3자 이상 50자 이하로 입력해 주세요.')
      .replace(/^email: .*/, '이메일 형식이 올바르지 않아요.')
      .replace(/^password: .*/, '비밀번호는 8자 이상으로 입력해 주세요.')
      .replace(/^title: .*/, '상품명을 100자 이내로 입력해 주세요.')
      .replace(/^(startPrice|bidUnit): .*/, '가격과 입찰 단위는 1원 이상이어야 해요.');
  };
  App.parseTime = (iso) => new Date(iso);   // 서버가 주는 시각은 한국 시간 기준 (시간대 표시 없음)
  App.fmtTime = function (iso) {
    const d = App.parseTime(iso);
    const p = (n) => String(n).padStart(2, '0');
    return `${d.getMonth() + 1}월 ${d.getDate()}일 ${p(d.getHours())}:${p(d.getMinutes())}`;
  };
  /** 남은 시간을 사람이 읽기 쉬운 문장으로. */
  App.remaining = function (iso) {
    let s = Math.floor((App.parseTime(iso) - Date.now()) / 1000);
    if (s <= 0) return null;
    const d = Math.floor(s / 86400); s %= 86400;
    const h = Math.floor(s / 3600); s %= 3600;
    const m = Math.floor(s / 60); s %= 60;
    if (d > 0) return `${d}일 ${h}시간`;
    if (h > 0) return `${h}시간 ${m}분`;
    return `${m}분 ${s}초`;
  };
  /** 상태에 맞는 시간 안내: 시작 전이면 시작까지, 진행 중이면 종료까지 */
  App.timeText = function (a) {
    if (a.status === 'ENDED') return '종료됐어요';
    const target = a.status === 'SCHEDULED' ? a.startAt : a.endAt;
    const r = App.remaining(target);
    if (!r) return a.status === 'SCHEDULED' ? '곧 시작해요' : '곧 종료돼요';
    return a.status === 'SCHEDULED' ? `${r} 뒤 시작` : `${r} 남음`;
  };

  App.toast = function (msg, type) {
    document.querySelectorAll('.toast').forEach((t) => t.remove());
    const t = App.el('div', { class: 'toast ' + (type || ''), role: 'status', text: msg });
    document.body.append(t);
    setTimeout(() => t.remove(), 3500);
  };

  // ---------- 상단 메뉴 ----------
  App.renderNav = function () {
    const host = App.$('nav');
    if (!host) return;
    const user = App.getUser();
    const nav = App.el('nav', {},
      App.el('a', { href: 'index.html', text: '경매 목록' }),
      App.el('a', { href: 'new.html', text: '경매 등록' }));
    const right = user
      ? App.el('span', {}, App.el('span', { class: 'me', text: user + ' 님  ' }),
          App.el('button', { class: 'btn ghost small', text: '로그아웃', onclick: () => { App.logout(); location.href = 'index.html'; } }))
      : App.el('a', { class: 'btn small', href: 'login.html', text: '로그인 / 가입' });
    nav.append(App.el('span', { style: 'flex:1' }), right);
    host.replaceChildren(App.el('div', { class: 'wrap' }, App.el('a', { class: 'brand', href: 'index.html', text: '실시간 경매' }), nav));
  };
  // 다른 탭에서 로그인/로그아웃하면 이 탭도 새로고침해서 같은 계정으로 맞춘다
  window.addEventListener('storage', (e) => {
    if (e.key === TOKEN_KEY || e.key === USER_KEY) location.reload();
  });
  document.addEventListener('DOMContentLoaded', App.renderNav);
})();
