package com.projectorhome.launcher

/** The upload page shown in a phone or computer browser. (No dollar signs allowed in here.) */
object TransferPage {
    val HTML = """<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>Projector Home</title>
<style>
*{box-sizing:border-box}
body{font-family:system-ui,-apple-system,Segoe UI,Roboto,sans-serif;background:#0e1621;color:#eee;margin:0 auto;padding:20px;max-width:960px}
h1{font-weight:400;margin:4px 0 16px}
.tabs{display:flex;gap:8px;margin-bottom:14px}
.tabs button{flex:1;padding:12px;font-size:17px;border:0;border-radius:10px;background:#17222e;color:#eee;cursor:pointer}
.tabs button.on{background:#4fc3f7;color:#000}
.drop{border:2px dashed #4fc3f7;border-radius:14px;padding:30px 16px;text-align:center;margin-bottom:12px;color:#b0bec5}
.drop.over{background:#17324a}
.pick{display:inline-block;margin-top:12px;padding:12px 22px;background:#4fc3f7;color:#000;border:0;border-radius:10px;cursor:pointer;font-size:16px}
.note{color:#ffd180;margin:6px 0 12px}
.prog div{margin:4px 0;font-size:14px;color:#b0bec5}
.magform p{color:#b0bec5;margin:0 0 10px}
.addrow{display:flex;gap:8px}
.addrow input{flex:1;padding:12px;font-size:16px;border-radius:10px;border:1px solid #37474f;background:#17222e;color:#eee}
.addrow .pick{margin-top:0}
.grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(160px,1fr));gap:10px;margin-top:10px}
.item{background:#17222e;border-radius:10px;overflow:hidden;font-size:13px}
.item img{width:100%;height:100px;object-fit:cover;display:block;background:#000}
.item img.cover{height:200px}
.row{display:flex;align-items:center;justify-content:space-between;padding:8px;gap:6px}
.name{overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.del{background:#c62828;color:#fff;border:0;border-radius:6px;padding:5px 9px;cursor:pointer;flex-shrink:0}
.empty{color:#78909c}
.sysrow{margin:0 0 12px}
.sysrow select{padding:12px;font-size:16px;border-radius:10px;border:1px solid #37474f;background:#17222e;color:#eee;width:100%}
.gameicon{height:100px;display:flex;align-items:center;justify-content:center;font-size:40px;background:#000}
</style></head>
<body>
<h1>Projector Home</h1>
<div class="tabs">
  <button id="tp" class="on">Pictures</button>
  <button id="tm">Music</button>
  <button id="tg">Magazines</button>
  <button id="tr">Games</button>
</div>
<div id="note" class="note"></div>
<div id="sysrow" class="sysrow" style="display:none">
  <select id="sys">
    <option value="spectrum">ZX Spectrum 128K</option>
    <option value="c16">Commodore 16 / Plus/4</option>
    <option value="megadrive">Sega Mega Drive</option>
    <option value="snes">Super Nintendo (SNES)</option>
    <option value="arcade">Arcade (FinalBurn Neo)</option>
  </select>
</div>
<div id="uploader">
  <div class="drop" id="drop">Drop files here, or
  <br><label class="pick">Choose files<input id="file" type="file" multiple hidden></label></div>
  <div class="prog" id="prog"></div>
</div>
<div id="magform" class="magform" style="display:none">
  <p>Paste a link to a magazine on archive.org (for example https://archive.org/details/tv-times-dec-06-jan-07) and press Add.
  It appears in the Magazines tile on the projector.</p>
  <div class="addrow"><input id="link" type="url" placeholder="https://archive.org/details/..."><button id="add" class="pick">Add</button></div>
  <div class="prog" id="magstatus"></div>
</div>
<div id="files" class="grid"></div>
<script>
var kind = 'pictures';
var info = {};
function el(id) { return document.getElementById(id); }
function setKind(k) {
  kind = k;
  el('tp').className = (k == 'pictures') ? 'on' : '';
  el('tm').className = (k == 'music') ? 'on' : '';
  el('tg').className = (k == 'magazines') ? 'on' : '';
  el('tr').className = (k == 'games') ? 'on' : '';
  el('sysrow').style.display = (k == 'games') ? '' : 'none';
  el('uploader').style.display = (k == 'magazines') ? 'none' : '';
  el('magform').style.display = (k == 'magazines') ? '' : 'none';
  // iPhones grey out MP3s when asked for 'audio/*', so the music tab accepts any file
  // and the projector checks the type itself.
  el('file').accept = (k == 'pictures') ? 'image/*' : '';
  if (k == 'games') { el('file').accept = ''; }
  load();
}
el('tp').onclick = function () { setKind('pictures'); };
el('tm').onclick = function () { setKind('music'); };
el('tg').onclick = function () { setKind('magazines'); };
el('tr').onclick = function () { setKind('games'); };
el('sys').onchange = function () { render(); };
function target() { return (kind == 'games') ? el('sys').value : kind; }
var GAME_TYPES = {
  spectrum: '.tap .tzx .z80 .sna .szx .dsk .trd .scl .rzx',
  c16: '.prg .tap .d64 .t64 .crt .p00',
  megadrive: '.md .bin .gen .smd .zip',
  snes: '.sfc .smc .zip',
  arcade: '.zip from a FinalBurn Neo romset (e.g. pacman.zip, sf2.zip), not renamed or unzipped'
};
function size(n) { return n > 1048576 ? (n / 1048576).toFixed(1) + ' MB' : Math.round(n / 1024) + ' KB'; }
function load() {
  fetch('/api/list').then(function (r) { return r.json(); }).then(function (d) { info = d; render(); });
}
function delButton(onDelete) {
  var b = document.createElement('button');
  b.className = 'del';
  b.textContent = (kind == 'magazines') ? 'Remove' : 'Delete';
  b.onclick = onDelete;
  return b;
}
function render() {
  var box = el('files');
  box.innerHTML = '';
  if (kind == 'magazines') {
    el('note').textContent = '';
    var mags = info.magazines || [];
    if (!mags.length) { box.innerHTML = '<p class="empty">No magazines yet.</p>'; return; }
    mags.forEach(function (m) {
      var d = document.createElement('div');
      d.className = 'item';
      var img = document.createElement('img');
      img.className = 'cover';
      img.loading = 'lazy';
      img.src = 'https://archive.org/services/img/' + encodeURIComponent(m.id);
      d.appendChild(img);
      var row = document.createElement('div');
      row.className = 'row';
      var n = document.createElement('span');
      n.className = 'name';
      n.textContent = m.title;
      n.title = m.title + ' (' + m.pages + ' pages)';
      row.appendChild(n);
      row.appendChild(delButton(function () {
        if (!confirm('Remove ' + m.title + ' from the library?')) return;
        fetch('/magazines/remove?id=' + encodeURIComponent(m.id), { method: 'POST' }).then(load);
      }));
      d.appendChild(row);
      box.appendChild(d);
    });
    return;
  }
  var to = target();
  var list = (kind == 'games') ? ((info.games || {})[to] || []) : (info[kind] || []);
  if (kind == 'games') {
    var note = 'Game files: ' + GAME_TYPES[to] + '. Optional cover: upload a picture with the same name as the game (e.g. Manic Miner.tzx + Manic Miner.jpg).';
    if (to == 'arcade') {
      var hasNeo = list.some(function (f) { return f.name.toLowerCase() == 'neogeo.zip'; });
      note = 'Game files: ' + GAME_TYPES[to] + '. Covers (the original flyers) are found automatically. ' +
        (hasNeo ? 'Neo Geo BIOS (neogeo.zip) is installed.' : 'For Neo Geo games, also upload neogeo.zip (the Neo Geo BIOS).');
    }
    el('note').textContent = note;
  } else {
    var src = (kind == 'pictures') ? info.pictureSource : info.musicSource;
    el('note').textContent = (src == 'uploads') ? '' :
      'To use these on the projector, open Launcher settings and set the ' +
      (kind == 'pictures' ? 'picture' : 'music') + ' source to "Wi-Fi uploads".';
  }
  if (!list.length) { box.innerHTML = '<p class="empty">Nothing uploaded yet.</p>'; return; }
  list.forEach(function (f) {
    var d = document.createElement('div');
    d.className = 'item';
    var isImage = /\.(png|jpe?g|webp|gif|bmp)/i.test(f.name);
    if (kind == 'pictures' || (kind == 'games' && isImage)) {
      var img = document.createElement('img');
      img.loading = 'lazy';
      img.src = '/file?to=' + to + '&name=' + encodeURIComponent(f.name);
      d.appendChild(img);
    } else if (kind == 'games') {
      var icon = document.createElement('div');
      icon.className = 'gameicon';
      icon.textContent = '\uD83D\uDCFC';
      d.appendChild(icon);
    }
    var row = document.createElement('div');
    row.className = 'row';
    var n = document.createElement('span');
    n.className = 'name';
    n.textContent = f.name;
    n.title = f.name + ' (' + size(f.size) + ')';
    var k = to;
    row.appendChild(n);
    row.appendChild(delButton(function () {
      if (!confirm('Delete ' + f.name + '?')) return;
      fetch('/delete?to=' + k + '&name=' + encodeURIComponent(f.name), { method: 'POST' }).then(load);
    }));
    d.appendChild(row);
    box.appendChild(d);
  });
}
function upload(files) {
  var queue = Array.prototype.slice.call(files);
  var k = target();
  function next() {
    if (!queue.length) { load(); return; }
    var f = queue.shift();
    var line = document.createElement('div');
    line.textContent = f.name + ' ...';
    el('prog').insertBefore(line, el('prog').firstChild);
    var x = new XMLHttpRequest();
    x.open('POST', '/upload?to=' + k + '&name=' + encodeURIComponent(f.name));
    x.upload.onprogress = function (e) {
      if (e.lengthComputable) line.textContent = f.name + '  ' + Math.round(e.loaded * 100 / e.total) + '%';
    };
    x.onload = function () {
      var extra = '';
      if (x.status == 200) {
        try { var r = JSON.parse(x.responseText); if (r.message) { extra = ' : ' + r.message; } } catch (e) {}
        line.textContent = f.name + '  ✓ done' + extra;
      } else {
        line.textContent = f.name + '  ✗ ' + x.responseText;
      }
      next();
    };
    x.onerror = function () { line.textContent = f.name + '  ✗ failed'; next(); };
    x.send(f);
  }
  next();
}
function addMagazine() {
  var link = el('link').value.trim();
  if (!link) return;
  var status = el('magstatus');
  status.textContent = 'Looking it up on archive.org ...';
  el('add').disabled = true;
  fetch('/magazines/add?link=' + encodeURIComponent(link), { method: 'POST' })
    .then(function (r) { return r.text().then(function (t) { return { ok: r.ok, text: t }; }); })
    .then(function (res) {
      el('add').disabled = false;
      if (res.ok) {
        var d = JSON.parse(res.text);
        status.textContent = '✓ Added: ' + d.title;
        el('link').value = '';
        load();
      } else {
        status.textContent = '✗ ' + res.text;
      }
    })
    .catch(function () {
      el('add').disabled = false;
      status.textContent = '✗ Couldn\'t reach the projector';
    });
}
el('add').onclick = addMagazine;
el('link').onkeydown = function (e) { if (e.key == 'Enter') addMagazine(); };
el('file').onchange = function () { upload(this.files); this.value = ''; };
var drop = el('drop');
drop.ondragover = function (e) { e.preventDefault(); drop.className = 'drop over'; };
drop.ondragleave = function () { drop.className = 'drop'; };
drop.ondrop = function (e) { e.preventDefault(); drop.className = 'drop'; upload(e.dataTransfer.files); };
setKind('pictures');
</script>
</body></html>
"""
}
