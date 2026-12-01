/* Minimal template runtime: renders the prototype's markup ({{holes}}, sc-if, sc-for, events) with Preact. */
(function () {
  var h = preact.h, Fragment = preact.Fragment;
  var HOLE = /\{\{\s*([^}]+?)\s*\}\}/g;
  var EVENTS = { onclick: 'onClick', onscroll: 'onScroll', onchange: 'onInput', oninput: 'onInput', onpointerdown: 'onPointerDown', onpointerup: 'onPointerUp', onpointerleave: 'onPointerLeave', onpointercancel: 'onPointerCancel', oncontextmenu: 'onContextMenu' };

  function lookup(path, scope) {
    if (path === 'true') return true;
    if (path === 'false') return false;
    if (path === 'null') return null;
    if (/^-?\d+(\.\d+)?$/.test(path)) return Number(path);
    if (/^(['"]).*\1$/.test(path)) return path.slice(1, -1);
    var parts = path.split('.'), v = scope;
    for (var i = 0; i < parts.length; i++) { if (v == null) return undefined; v = v[parts[i]]; }
    return v;
  }
  function str(v) { return v === undefined || v === null || v === false ? '' : String(v); }

  function compileValue(raw) {
    var whole = raw.match(/^\s*\{\{\s*([^}]+?)\s*\}\}\s*$/);
    if (whole) { var p = whole[1]; return function (sc) { return lookup(p, sc); }; }
    if (raw.indexOf('{{') === -1) return function () { return raw; };
    var parts = [], last = 0, m; HOLE.lastIndex = 0;
    while ((m = HOLE.exec(raw))) { parts.push(raw.slice(last, m.index)); parts.push({ p: m[1] }); last = m.index + m[0].length; }
    parts.push(raw.slice(last));
    return function (sc) { var o = ''; for (var i = 0; i < parts.length; i++) o += typeof parts[i] === 'string' ? parts[i] : str(lookup(parts[i].p, sc)); return o; };
  }

  function compileChildren(node) {
    var out = [];
    for (var c = node.firstChild; c; c = c.nextSibling) { var f = compile(c); if (f) out.push(f); }
    return function (sc) { var r = new Array(out.length); for (var i = 0; i < out.length; i++) r[i] = out[i](sc); return r; };
  }

  function compile(node) {
    if (node.nodeType === 3) {
      var t = node.nodeValue;
      if (!t.trim() && t.indexOf('\n') !== -1) return null;
      var f = compileValue(t);
      return function (sc) { return str(f(sc)); };
    }
    if (node.nodeType !== 1) return null;
    var tag = node.localName;
    if (tag === 'sc-if') {
      var cond = compileValue(node.getAttribute('value') || '');
      var kids = compileChildren(node);
      return function (sc) { return cond(sc) ? h(Fragment, null, kids(sc)) : null; };
    }
    if (tag === 'sc-for') {
      var list = compileValue(node.getAttribute('list') || ''), as = node.getAttribute('as') || 'item';
      var body = compileChildren(node);
      return function (sc) {
        var arr = list(sc) || [], res = [];
        for (var i = 0; i < arr.length; i++) { var s2 = Object.create(sc); s2[as] = arr[i]; s2.$index = i; res.push(h(Fragment, null, body(s2))); }
        return res;
      };
    }
    var attrs = [];
    for (var i = 0; i < node.attributes.length; i++) {
      var a = node.attributes[i], name = a.name;
      if (name.indexOf('hint-') === 0) continue;
      if (EVENTS[name]) name = EVENTS[name];
      attrs.push([name, compileValue(a.value)]);
    }
    var children = compileChildren(node.content || node);
    return function (sc) {
      var props = {};
      for (var j = 0; j < attrs.length; j++) {
        var v = attrs[j][1](sc);
        if (v === undefined) continue;
        props[attrs[j][0]] = v;
      }
      return h(tag, props, children(sc));
    };
  }

  window.compileTemplate = function (el) {
    var root = null;
    var content = el.content || el;
    for (var c = content.firstChild; c; c = c.nextSibling) if (c.nodeType === 1) { root = c; break; }
    return compile(root);
  };

  window.DCLogic = function DCLogic(props) { preact.Component.call(this, props); };
  DCLogic.prototype = Object.create(preact.Component.prototype);
  DCLogic.prototype.constructor = DCLogic;
  DCLogic.prototype.render = function () { return window.__template(this.renderVals()); };
})();
