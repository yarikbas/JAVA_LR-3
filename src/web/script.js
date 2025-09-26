const gridEl = document.getElementById('grid');
const roundEl = document.getElementById('round');
const currentEl = document.getElementById('current');
const draftModeEl = document.getElementById('draftMode');
const logEl = document.getElementById('log');
const team1Info = document.getElementById('team1Info');
const team2Info = document.getElementById('team2Info');
const draft1Cnt = document.getElementById('draft1Cnt');
const draft2Cnt = document.getElementById('draft2Cnt');

const endTurnBtn = document.getElementById('endTurnBtn');
const refreshBtn = document.getElementById('refreshBtn');
const draftAddBtn = document.getElementById('draftAddBtn');
const draftDone1 = document.getElementById('draftDone1');
const draftDone2 = document.getElementById('draftDone2');
const draftReset = document.getElementById('draftReset');
const draftTeamSel = document.getElementById('draftTeam');
const draftTypeSel = document.getElementById('draftType');

let state = null;
let selectedUnitId = null; // id свого обраного юніта

function getIconInfo(type, team) {
    // Прагнемо /icons/<Type>.png; якщо немає — емодзі
    const icon = `/icons/${type}.png`;
    const emojiMap = {
        WorkerDroid: '🛠️', BulwarkDroid: '🛡️', MarksmanDroid: '🎯',
        RunnerDroid: '🏃', ShockerDroid: '⚡', StabberDroid: '🗡️', KamikazeDroid: '💥'
    };
    const emoji = emojiMap[type] || '🤖';
    return { icon, emoji, teamClass: team === 1 ? 't1' : 't2' };
}

function chebyshev(a,b){ return Math.max(Math.abs(a.x-b.x), Math.abs(a.y-b.y)); }

async function fetchState() {
    const res = await fetch('/state');
    state = await res.json();
    render();
}

function render() {
    roundEl.textContent = state.round;
    currentEl.textContent = state.currentPlayer;
    draftModeEl.textContent = String(state.draftMode);

    // Поле 9x9
    gridEl.innerHTML = '';
    const W = state.map.w, H = state.map.h;

    // швидкий індекс перешкод
    const obstacles = new Set(state.map.obstacles.map(([x,y]) => `${x},${y}`));

    // індекс юнітів: для кліку й рендера
    const units = {};
    const team1 = state.team1 || [];
    const team2 = state.team2 || [];
    [...team1, ...team2].forEach(u => { units[`${u.x},${u.y}`] = u; });

    // намалювати клітинки
    for (let y=0; y<H; y++) {
        for (let x=0; x<W; x++) {
            const cell = document.createElement('div');
            cell.className = 'cell';
            cell.dataset.x = x;
            cell.dataset.y = y;

            if (obstacles.has(`${x},${y}`)) {
                cell.classList.add('x');
            }

            const u = units[`${x},${y}`];
            if (u) {
                const team = team1.some(t=>t.id===u.id) ? 1 : 2;
                cell.classList.add(team===1?'t1':'t2');
                const { icon, emoji } = getIconInfo(u.type, team);
                const img = document.createElement('img');
                img.src = icon;
                img.alt = u.type;
                img.onerror = () => {
                    img.remove();
                    const span = document.createElement('span');
                    span.className = 'emoji';
                    span.textContent = emoji;
                    cell.appendChild(span);
                };
                cell.appendChild(img);

                // підпис hp маленький
                cell.title = `${u.type} (${u.hp}/${u.maxHp}) dmg=${u.dmg} r=${u.range}`;

                // виділення
                if (u.id === selectedUnitId) cell.classList.add('sel');
            }

            // обробка кліків:
            // - якщо клік по своєму юніту → вибір
            // - якщо клік по ворогові та є свій вибраний → атака
            cell.addEventListener('click', () => handleCellClick(x,y,u));

            gridEl.appendChild(cell);
        }
    }

    // підсвітка досяжності (дуже спрощено: 1 крок руху + зона атаки)
    highlightHints();

    // інфо по командам
    team1Info.textContent = team1.map(u => `${u.type}[${u.id.slice(0,4)}] (${u.hp}/${u.maxHp})`).join('\n');
    team2Info.textContent = team2.map(u => `${u.type}[${u.id.slice(0,4)}] (${u.hp}/${u.maxHp})`).join('\n');

    draft1Cnt.textContent = (state.draft1||[]).length;
    draft2Cnt.textContent = (state.draft2||[]).length;

    // лог
    logEl.textContent = (state.log || []).slice(-100).join('\n');

    // кнопки доступності
    endTurnBtn.disabled = !!state.draftMode;
}

function handleCellClick(x,y,u) {
    // якщо клік по власному юніту — вибираємо
    if (u && isMine(u)) {
        selectedUnitId = u.id;
        render();
        return;
    }
    // якщо по ворогу — спробувати атакувати
    if (u && !isMine(u) && selectedUnitId) {
        action('attack', { unitId: selectedUnitId, targetId: u.id });
        return;
    }
}

function isMine(u) {
    // юніт належить поточному гравцю, якщо його id є в відповідній команді
    const mineList = state.currentPlayer === 1 ? state.team1 : state.team2;
    return mineList && mineList.some(t => t.id === u.id);
}

function highlightHints() {
    if (!selectedUnitId) return;
    const mineList = state.currentPlayer === 1 ? state.team1 : state.team2;
    const me = mineList.find(u => u.id === selectedUnitId);
    if (!me) return;

    // підсвітити 8 сусідніх для руху (логіка сервера все одно валідує)
    const neigh = [-1,0,1];
    for (let dy of neigh) for (let dx of neigh) {
        if (dx===0 && dy===0) continue;
        markCell(me.x + Math.sign(dx), me.y + Math.sign(dy), 'hl-move');
    }

    // підсвітити ворогів у радіусі атаки (Chebyshev ≤ range)
    const enemies = state.currentPlayer === 1 ? state.team2 : state.team1;
    enemies.forEach(e => {
        if (chebyshev(me, e) <= me.range) markCell(e.x, e.y, 'hl-attack');
    });
}

function markCell(x,y,cls){
    const q = `.cell[data-x="${x}"][data-y="${y}"]`;
    const el = document.querySelector(q);
    if (el) el.classList.add(cls);
}

async function action(type, params={}) {
    // form-urlencoded
    const data = new URLSearchParams({ type, ...params });
    const res = await fetch('/action', { method:'POST', headers:{'Content-Type':'application/x-www-form-urlencoded'}, body:String(data) });
    if (!res.ok && res.status !== 204) {
        const txt = await res.text();
        alert(`Помилка дії (${type}): ${res.status} ${txt}`);
    }
    await fetchState();
}

/* події UI */
endTurnBtn.addEventListener('click', () => action('endTurn'));
refreshBtn.addEventListener('click', () => fetchState());

// рух вибраного юніта
document.querySelectorAll('[data-move]').forEach(btn => {
    btn.addEventListener('click', () => {
        if (!selectedUnitId) return;
        const [dx,dy] = btn.getAttribute('data-move').split(',').map(Number);
        action('move', { unitId: selectedUnitId, dx, dy });
    });
});

// драфт
draftAddBtn.addEventListener('click', () => {
    const team = draftTeamSel.value;
    const type = draftTypeSel.value;
    action('draftAdd', { team, droidType: type });
});
draftDone1.addEventListener('click', () => action('draftDone', { team: 1 }));
draftDone2.addEventListener('click', () => action('draftDone', { team: 2 }));
draftReset.addEventListener('click', () => action('draftReset'));

// автооновлення раз на 2 секунди (можеш вимкнути)
let poll;
function startPolling(){
    clearInterval(poll);
    poll = setInterval(fetchState, 2000);
}
startPolling();

// перше завантаження
fetchState().catch(console.error);
