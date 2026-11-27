/* Section behaviour for Lexi Viewer pages. Names start with "lexi" to stay clear of book scripts. */
function lexiToggle(header) {
  var s = header.parentNode;
  if (s.className.indexOf('closed') >= 0) s.className = s.className.replace(/\s*closed/, '');
  else s.className += ' closed';
}
function lexiAll(open) {
  var list = document.querySelectorAll('.sec');
  for (var i = 0; i < list.length; i++) {
    list[i].className = list[i].className.replace(/\s*closed/, '') + (open ? '' : ' closed');
  }
}
function lexiJump(i) {
  var s = document.getElementById('sec' + i);
  if (!s) return;
  s.className = s.className.replace(/\s*closed/, '');
  s.scrollIntoView();
}
