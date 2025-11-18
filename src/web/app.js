const $ = (s)=>document.querySelector(s);
const fmt = (s)=>{
  const m=Math.floor(s/60), sec=s%60; return `${String(m).padStart(2,'0')}:${String(sec).padStart(2,'0')}`;
};

async function api(path, method='GET', data){
  const res = await fetch(path, {method, headers:{'Content-Type':'application/json'}, body: data? JSON.stringify(data): undefined});
  if (!res.ok) throw new Error(await res.text());
  return res.headers.get('content-type')?.includes('application/json') ? res.json() : res.text();
}

async function refresh(){
  try{
    const st = await api('/api/status');
    // Update only non-input UI elements here to keep UX clean
    $('#phase').textContent = st.phase;
    $('#time').textContent = fmt(st.remainingSeconds||0);

    // Reflect running state by disabling/enabling controls cleanly
    const running = !!st.running && st.phase !== 'idle';
    ['#focusMinutes','#breakMinutes','#playlistUrl','#songUrl','#savePlaylist','#addSong','#clearQueue'].forEach(sel=>{
      const el = $(sel);
      if (el) el.disabled = running && sel !== '#stopBtn';
    });
    // Start is disabled while running; Stop is enabled while running
    $('#startBtn').disabled = running;
    $('#stopBtn').disabled = !running;

    // Do not overwrite input values; only set autoControl checkbox from status if not interacting
    const ac = $('#autoControl');
    if (document.activeElement !== ac && typeof st.autoControl === 'boolean') ac.checked = st.autoControl;
    const spa = $('#preferSpotifyApp');
    if (document.activeElement !== spa && typeof st.preferSpotifyApp === 'boolean') spa.checked = st.preferSpotifyApp;

    // Update queue
    const q = $('#queue');
    q.innerHTML = '';
    (st.queue||[]).forEach(u=>{
      const li = document.createElement('li');
      li.textContent = u;
      q.appendChild(li);
    })
  }catch(e){ console.error('[refresh error]', e); }
}

async function start(){
  const focus = parseInt($('#focusMinutes').value,10)||25;
  const brk = parseInt($('#breakMinutes').value,10)||5;
  const autoControl = !!$('#autoControl').checked;
  const preferSpotifyApp = !!$('#preferSpotifyApp').checked;
  await api('/api/start','POST',{focusMinutes:focus, breakMinutes:brk, autoControl, preferSpotifyApp});
  await refresh();
}
async function stop(){ await api('/api/stop','POST',{}); await refresh(); }
async function savePlaylist(){ const url=$('#playlistUrl').value.trim(); if(url) await api('/api/setPlaylist','POST',{url}); await refresh(); }
async function addSong(){ const url=$('#songUrl').value.trim(); if(url){ await api('/api/addSong','POST',{url}); $('#songUrl').value=''; } await refresh(); }
async function clearQueue(){ await api('/api/clearQueue','POST',{}); await refresh(); }

$('#startBtn').addEventListener('click', start);
$('#stopBtn').addEventListener('click', stop);
$('#savePlaylist').addEventListener('click', savePlaylist);
$('#addSong').addEventListener('click', addSong);
$('#clearQueue').addEventListener('click', clearQueue);

refresh();
setInterval(refresh, 1000);
