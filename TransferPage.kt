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
.pick{display:inline-block;margin-top:12px;padding:12px 22px;background:#4fc3f7;color:#000;border-radius:10px;cursor:pointer;font-size:16px}
.note{color:#ffd180;margin:6px 0 12px}
.prog div{margin:4px 0;font-size:14px;color:#b0bec5}
.grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(160px,1fr));gap:10px;margin-top:10px}
.item{background:#17222e;border-radius:10px;overflow:hidden;font-size:13px}
.item img{width:100%;height:100px;object-fit:cover;display:block;background:#000}
.row{display:flex;align-items:center;justify-content:space-between;padding:8px;gap:6px}
.name{overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.del{background:#c62828;color:#fff;border:0;border-radius:6px;padding:5px 9px;cursor:pointer;flex-shrink:0}
.empty{color:#78909c}
</style></head>
<body>
<h1>Projector Home</h1>
<div class="tabs"><button id="tp" class="on">Pictures</button><button id="tm">Music</button></div>
<div id="note" class="note"></div>
<div class="drop" id="drop">Drop files here, or
<br><label class="pick">Choose files<input id="file" type="file" multiple hidden></label></div>
<div class="prog" id="prog"></div>
<div id="files" class="grid"></div>
<script>
var kind = 'pictures';
var info = {};
function el(id) { return document.getElementById(id); }
function setKind(k) {
  kind = k;
  el('tp').className = (k == 'pictures') ? 'on' : '';
  el('tm').className = (k == 'music') ? 'on' : '';
  // iPhones grey out MP3s when asked for 'audio/*', so the music tab accepts any file
  // and the projector checks the type itself.
  el('file').accept = (k == 'pictures') ? 'image/*' : '';
  load();
}
el('tp').onclick = function () { setKind('pictures'); };
el('tm').onclick = function () { setKind('music'); };
function size(n) { return n > 1048576 ? (n / 1048576).toFixed(1) + ' MB' : Math.round(n / 1024) + ' KB'; }
function load() {
  fetch('/api/list').then(function (r) { return r.json(); }).then(function (d) { info = d; render(); });
}
function render() {
  var list = info[kind] || [];
  var box = el('files');
  box.innerHTML = '';
  var src = (kind == 'pictures') ? info.pictureSource : info.musicSource;
  el('note').textContent = (src == 'uploads') ? '' :
    'To use these on the projector, open Launcher settings and set the ' +
    (kind == 'pictures' ? 'picture' : 'music') + ' source to "Wi-Fi uploads".';
  if (!list.length) { box.innerHTML = '<p class="empty">Nothing uploaded yet.</p>'; return; }
  list.forEach(function (f) {
    var d = document.createElement('div');
    d.className = 'item';
    if (kind == 'pictures') {
      var img = document.createElement('img');
      img.loading = 'lazy';
      img.src = '/file?to=pictures&name=' + encodeURIComponent(f.name);
      d.appendChild(img);
    }
    var row = document.createElement('div');
    row.className = 'row';
    var n = document.createElement('span');
    n.className = 'name';
    n.textContent = f.name;
    n.title = f.name + ' (' + size(f.size) + ')';
    var b = document.createElement('button');
    b.className = 'del';
    b.textContent = 'Delete';
    b.onclick = function () {
      if (!confirm('Delete ' + f.name + '?')) return;
      fetch('/delete?to=' + kind + '&name=' + encodeURIComponent(f.name), { method: 'POST' }).then(load);
    };
    row.appendChild(n);
    row.appendChild(b);
    d.appendChild(row);
    box.appendChild(d);
  });
}
function upload(files) {
  var queue = Array.prototype.slice.call(files);
  var k = kind;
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
      line.textContent = f.name + (x.status == 200 ? '  ✓ done' : '  ✗ ' + x.responseText);
      next();
    };
    x.onerror = function () { line.textContent = f.name + '  ✗ failed'; next(); };
    x.send(f);
  }
  next();
}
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
