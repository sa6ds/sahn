// What Sahn asks of the TV, answered for LG (webOS), Samsung (Tizen) and Fire TVs that run Vega OS.
// On Android, Bridge.java answers. Anything left out here is done by the page itself, or hidden.
// BOX_KIND and BOX_VERSION are filled in by build.mjs.
(function () {
  var LG = BOX_KIND == 'lg', VEGA = BOX_KIND == 'vega', SAMSUNG = !LG && !VEGA, app = {}, tz = window.tizen, say = function (m) { toast(m) };
  var get = function (k, d) { try { return JSON.parse(localStorage.getItem(k)) || d } catch (e) { return d } };

  // localStorage can take a minute to reach the disk, so closing Sahn right after setting it up would lose the city.
  // A second copy is written at once, and put back if it turns out to be the newer one. "saves" counts, so the clock doesn't matter
  try {
    var put = Storage.prototype.setItem, soon, box = new Promise(function (yes, no) {
      var r = indexedDB.open('sahn', 1);
      r.onupgradeneeded = function () { r.result.createObjectStore('kept') };
      r.onerror = no; r.onsuccess = function () { yes(r.result) };
    });
    var checked = box.then(function (db) { return new Promise(function (yes, no) {
      var r = db.transaction('kept').objectStore('kept').get('all');
      r.onerror = no;
      r.onsuccess = function () {
        var all = r.result;
        if (!all || all.saves <= get('saves', 0)) return yes(db);
        for (var k in all) put.call(localStorage, k, all[k]);
        location.reload(); // and never yes, so nothing older is written over it
      };
    }) });
    var keep = function () { checked.then(function (db) {
      put.call(localStorage, 'saves', get('saves', 0) + 1);
      db.transaction('kept', 'readwrite', { durability: 'strict' }).objectStore('kept').put(Object.assign({}, localStorage), 'all');
    }).catch(function () { }) };
    checked.catch(function () { });
    Storage.prototype.setItem = function (k, v) { put.call(this, k, v); clearTimeout(soon); soon = setTimeout(keep, 200) };
  } catch (e) { }

  // Each TV has its own names for apps. Where an app has had several, all are tried, newest first
  var IDS = LG ? {
    YouTube: ['youtube.leanback.v4'], Netflix: ['netflix'], 'Prime Video': ['amazon'], Hulu: ['hulu'],
    'Disney+': ['com.disney.disneyplus-prod'], 'Apple TV': ['com.apple.appletv'], Plex: ['cdp-30'],
    'TV settings': ['com.palm.app.settings'], 'LG Content Store': ['com.webos.app.discovery']
  } : VEGA ? { // store numbers, from the stick's own list of remote buttons. The rest go by the name they have on other Fire TVs
    YouTube: ['android?asin=B07T771SPH'], Netflix: ['?si=B0DJQ2BS37'], 'Prime Video': ['?si=B0FGKQNLRF'], Hulu: ['android?asin=B00F4A1GN6'],
    'Disney+': ['android?asin=B07Y8SJGCV'], 'Apple TV': ['android?p=com.apple.atve.amazon.appletv'], Peacock: ['android?asin=B08BG9MPT9'], DAZN: ['android?asin=B01IPC7MBE']
  } : {
    YouTube: ['111299001912'], Netflix: ['3201907018807', '11101200001'], 'Prime Video': ['3201910019365', '3201512006785'],
    'Apple TV': ['3201807016597'], Hulu: ['3201601007625'], 'Disney+': ['3201901017640', '3202204027038', '3202009021709'],
    Plex: ['3201512006963'], Tubi: ['3201504001965'], 'Pluto TV': ['3201808016802'], 'Paramount+': ['3202110025305', '3201710014981'],
    ESPN: ['3201708014618'], Peacock: ['3202006020991'], Twitch: ['3202203026841'], DAZN: ['3201806016390'],
    'Red Bull TV': ['3201602007756'], TED: ['111299001922'], Crunchyroll: ['3201905018355']
  };
  var TOOL = { 'TV settings': 1, 'LG Content Store': 1 }, SIX = ['YouTube', 'Netflix', 'Prime Video', 'Apple TV', 'Hulu', 'Disney+'];
  var gone = get('gone', []), out = false, here = null; // apps that turned out not to be here, and the TV's own list if it gives one

  function lg(uri, data, done) {
    var B = window.PalmServiceBridge || window.WebOSServiceBridge;
    if (!B) return done({ returnValue: false });
    var b = app.call = new B(); // kept, or it can be thrown away before it answers
    b.onservicecallback = function (m) { var r; try { r = JSON.parse(m) } catch (e) { r = {} } done(r) };
    b.call(uri, JSON.stringify(data));
  }
  // Vega: App.js does what a page can't, and answers. null means no
  var asked = {}, asks = 0;
  function ask(m) {
    return new Promise(function (yes) {
      if (!window.ReactNativeWebView) return yes(null);
      m.id = ++asks; asked[m.id] = yes; ReactNativeWebView.postMessage(JSON.stringify(m));
    });
  }
  // Tries each name in turn. bad(true) means the TV says there is no such app
  function launchApp(ids, extra, bad) {
    var i = 0;
    (function next(missing) {
      var id = ids[i++];
      if (!id) return bad(missing);
      if (VEGA) return ask({ do: 'open', url: /^https:/.test(id) ? id : 'amzns://apps' + (id[0] == '?' ? '' : '/') + id }).then(function (r) { if (!r) next(false) });
      if (LG) {
        var o = { id: id }; if (extra) o.params = extra;
        return lg('luna://com.webos.applicationManager/launch', o, function (r) { if (!r.returnValue) next(r.errorCode == -101) });
      }
      var no = function (e) { next(!!e && e.name == 'NotFoundError') };
      try {
        if (extra) tz.application.launchAppControl(new tz.ApplicationControl('http://tizen.org/appcontrol/operation/view', null, null, null, [new tz.ApplicationControlData('PAYLOAD', [JSON.stringify(extra)])]), id, function () { }, function () { extra = null; i--; next() });
        else tz.application.launch(id, function () { }, no);
      } catch (e) { no(e) }
    })(false);
  }
  function open(n, extra) {
    launchApp(IDS[n] || [], extra, function (missing) {
      unzoom();
      if (missing && !TOOL[n]) {
        if (gone.indexOf(n) < 0) gone.push(n);
        localStorage.setItem('gone', JSON.stringify(gone));
        scan(); render();
        if (document.activeElement == document.body) first();
        say(n + " isn't on this TV");
      } else say(n == 'TV settings' ? 'Press Settings on your remote' : n == TV.shop ? 'Open ' + n + " from the TV's own home" : n + " didn't open. Try it from the TV's own home");
    });
  }
  function leave() {
    if (VEGA) return ask({ do: 'leave' });
    if (!LG) { try { tz.application.getCurrentApplication().exit() } catch (e) { } return }
    var p = window.webOSSystem || window.PalmSystem;
    if (p && p.platformBack) p.platformBack(); else window.close();
  }

  window.TV = {
    box: BOX_KIND, version: BOX_VERSION, shop: LG ? 'LG Content Store' : VEGA ? 'Appstore' : 'Samsung Apps',
    fire: function () { return false },
    inputs: function () { return '[]' },
    installed: function () {
      return JSON.stringify(Object.keys(IDS).filter(function (n) {
        if (TOOL[n]) return false;
        if (here) return IDS[n].some(function (i) { return here[i] });
        return gone.indexOf(n) < 0 && SIX.indexOf(n) >= 0;
      }).map(function (n) { return { n: n, p: '' } }));
    },
    open: function (n) {
      if (n == 'Amazon home') return leave();
      if (n == 'Appstore') n = TV.shop;
      if (/^pluto:/.test(n)) n = 'Pluto TV';
      open(n);
    },
    // An app this page has no sign of. It may be here all the same, so it's tried before saying where to get it
    find: function (pkg) {
      var n = Object.keys(STORE).filter(function (k) { return STORE[k] == pkg })[0], get = 'Get it from ' + TV.shop + ", on the TV's own home";
      if (VEGA && pkg) return launchApp(IDS[n] || ['android?p=' + pkg], null, function () { say(get) }); // opens it, or its page in the store
      if (!n || !IDS[n]) return say(get);
      launchApp(IDS[n], null, function () { say(get) });
    },
    video: function (id) {
      if (VEGA) return launchApp(['https://www.youtube.com/watch?v=' + id].concat(IDS.YouTube), null, function () { unzoom(); say("YouTube didn't open") });
      open('YouTube', LG ? { contentTarget: 'https://www.youtube.com/tv?v=' + id } : { values: 'v=' + id });
    },
    answer: function (id, r) { var f = asked[id]; delete asked[id]; if (f) f(r) },
    away: function (y) { if (!!y == out) return; out = !!y; out ? tvHidden() : tvShown(false) }
  };

  // Samsung can say which apps are here
  if (SAMSUNG && tz) try {
    tz.application.getAppsInfo(function (l) {
      here = {}; l.forEach(function (a) { here[a.id] = 1; here[String(a.id).split('.')[0]] = 1 });
      if (!Object.keys(IDS).some(function (n) { return IDS[n].some(function (i) { return here[i] }) })) here = null; // it only listed its own
      scan(); if (view == 'home' || view == 'apps') render();
    }, function () { });
  } catch (e) { }

  // The remote. Arrows and OK already arrive as ordinary keys
  var PLAY = { 415: 1, 19: 1, 10252: 1, 179: 1 }, leaving = 0, held = 0;
  if (SAMSUNG && tz) ['MediaPlayPause', 'MediaPlay', 'MediaPause', 'MediaStop', 'MediaTrackPrevious', 'MediaTrackNext'].forEach(function (k) { try { tz.tvinputdevice.registerKey(k) } catch (e) { } });
  function handled(e) { e.preventDefault(); e.stopImmediatePropagation() }
  addEventListener('keydown', function (e) {
    var k = e.keyCode;
    if (k == 461 || k == 10009 || k == 27) {
      handled(e);
      if (e.repeat || calm()) return;
      if (view != 'home') return back();
      if (Date.now() - leaving < 4e3) return leave();
      leaving = Date.now(); say('Press Back again to leave Sahn');
    } else if (PLAY[k]) { handled(e); calm(); if (want) { if (k != 415) stop() } else if (k != 19) start() }
    else if (k == 413) { handled(e); if (want) stop() }
    else if (k == 417 || k == 10233 || k == 228) { handled(e); if (want) go(1) }
    else if (k == 412 || k == 10232 || k == 227) { handled(e); if (want) go(-1) }
    else if (k == 13) { // Select, with holding it down
      handled(e);
      // Vega sends the same press again and again without saying it's a repeat
      var again = e.repeat || Date.now() - held < 1e3; held = Date.now();
      if (!again) tvSelect(1);
    }
  }, true);
  addEventListener('keyup', function (e) { if (e.keyCode == 13) { handled(e); held = 0; tvUp() } }, true);
  document.addEventListener('visibilitychange', function () { TV.away(document.hidden) });

  // The lists the Android app makes from public web pages. A TV that won't allow it gets null, and the page does without
  var page = function (u) { return VEGA ? ask({ do: 'read', url: u }).then(function (t) { if (!t) throw 0; return t }) : real(u, { cache: 'no-store' }).then(function (r) { if (!r.ok) throw 0; return r.text() }) };
  var one = function (t, re) { var m = re.exec(t); return m ? m[1] : null };
  var plain = function (t) { return t == null ? null : new DOMParser().parseFromString(t, 'text/html').body.textContent.trim() };
  var all = function (t, re) { var l = [], m; while (m = re.exec(t)) l.push(m); return l };
  var month = function (m) { return ('0' + ('JanFebMarAprMayJunJulAugSepOctNovDec'.indexOf(m) / 3 + 1)).slice(-2) }, TOM = 'https://www.rottentomatoes.com/';
  var MAKE = {
    'settings.json': function () { return Promise.resolve({}) },
    'live.json': function () {
      return page('https://www.youtube.com/channel/UCos52azQNBgW63_9uDJoPDA/live').then(function (t) {
        var id = one(t, /rel="canonical" href="https:\/\/www\.youtube\.com\/watch\?v=([\w-]{11})"/); return id ? { makkah: id } : {};
      });
    },
    'find.json': function (q) {
      return page('https://www.youtube.com/results?hl=en&search_query=' + encodeURIComponent(q)).then(function (t) {
        var l = all(t, /"videoRenderer":\{"videoId":"([\w-]{11})"/g), W = '("(?:[^"\\\\]|\\\\.)*")';
        if (!l.length) throw 0;
        return l.slice(0, 20).map(function (m, i) {
          var s = t.slice(m.index + m[0].length, Math.min(l[i + 1] ? l[i + 1].index : t.length, m.index + 20000)), v = { id: m[1] };
          [['title', '"title":\\{"runs":\\[\\{"text":' + W], ['by', '"ownerText":\\{"runs":\\[\\{"text":' + W], ['ch', '"ownerText":\\{.{0,900}?"browseId":("UC[\\w-]{22}")'],
          ['len', '"lengthText":\\{.{0,200}?"simpleText":("[\\d:]+")'], ['ago', '"publishedTimeText":\\{"simpleText":' + W]].forEach(function (a) { var x = one(s, new RegExp(a[1])); if (x) v[a[0]] = JSON.parse(x) });
          if (s.indexOf('BADGE_STYLE_TYPE_VERIFIED') >= 0) v.ok = 1;
          return v;
        }).filter(function (v) { return v.title });
      });
    },
    'theaters.json': function () {
      var out = [], seen = {}, none = function () { return '' };
      return Promise.all(['movies_in_theaters', 'movies_coming_soon'].map(function (l) { return page(TOM + 'browse/' + l + '/sort:popular').catch(none) })).then(function (ts) {
        ts.forEach(function (t) {
          var made = {};
          all(t, /"name":"([^"]+)"[^{}]*?"dateCreated":"?(\d{4})/g).forEach(function (m) { made[plain(m[1])] = +m[2] });
          t.split('data-qa="discovery-media-list-item"').slice(1).forEach(function (p) {
            var n = plain(one(p, /alt="([^"]+)"/)), u = one(p, /href="\/m\/([\w-]+)"/), im = plain(one(p, /src="(https:\/\/resizing\.flixster\.com\/[^"]+)"/)), d = /Open(?:ed|s) ([A-Z][a-z]{2}) (\d\d), (\d{4})/.exec(p);
            if (!n || !u || !im || !d || seen[n] || made[n] && made[n] < d[3] - 1) return;
            seen[n] = 1;
            var s = function (k) { return one(p, new RegExp('slot="' + k + '"[^>]*>\\s*(\\d+)%')) || '' };
            out.push({ n: out.length, t: n, u: u, d: d[3] + '-' + month(d[1]) + '-' + d[2], c: s('criticsScore'), a: s('audienceScore'), im: im, big: im.slice(im.lastIndexOf('/v2/') + 4) });
          });
        });
        if (!out.length) throw 0;
        return out;
      });
    },
    'film.json': function (q, u) {
      if (!/^[\w-]+$/.test(u)) return Promise.reject();
      return page(TOM + 'm/' + u).then(function (t) {
        var w = plain(one(t, /<rt-img\s+slot="iconic"[^>]*src="([^"]+)"/)) || '', g = one(t, /"genre":\[([^\]]*)\]/), r = /Release Date \(Streaming\)[\s\S]{0,400}?([A-Z][a-z]{2}) (\d+), (\d{4})/.exec(t);
        w = w.slice(w.lastIndexOf(',') + 1); if (w.lastIndexOf('/v2/') >= 0) w = w.slice(w.lastIndexOf('/v2/') + 4);
        var list = function (re, most) { return all(t, re).map(function (m) { return plain(m[1]) }).filter(function (x, i, l) { return ['', 'In Theaters', 'Stream'].indexOf(x) < 0 && l.indexOf(x) == i }).slice(0, most) };
        return { w: w, g: JSON.parse('[' + (g || '') + ']'), st: r ? r[3] + '-' + month(r[1]) + '-' + ('0' + r[2]).slice(-2) : '', min: one(t, /Runtime[\s\S]{0,300}?(\d+h(?: \d+m)?|\d+m)/) || '',
          syn: plain(one(t, /data-qa="synopsis-value"[^>]*>([^<]+)/)) || '', cast: list(/data-qa="person-name"[^>]*>\s*([^<]+?)\s*</g, 4), on: list(/slot="license">([^<]*)/g, 3) };
      });
    }
  };
  var real = window.fetch.bind(window);
  window.fetch = function (u, o) {
    var m = typeof u == 'string' && /^(\w+\.json)(?:\?(q|u)=(.*))?$/.exec(u);
    if (!m) return real(u, o);
    var v = decodeURIComponent(m[3] || '');
    return (MAKE[m[1]] ? MAKE[m[1]](v, v) : Promise.reject()).then(function (j) { return new Response(JSON.stringify(j)) }, function () { return new Response('', { status: 404 }) });
  };

  // Vega's web view won't follow a station from https to http, as this one asks. App.js finds where it leads
  if (VEGA) {
    var play = HTMLMediaElement.prototype.play;
    HTMLMediaElement.prototype.play = function () {
      var a = this, u = a.src;
      if (!/^https:\/\/stream\.radiojar\.com\//.test(u)) return play.call(a);
      return ask({ do: 'station', url: u }).then(function (to) {
        if (a.src != u) throw new DOMException('Stopped', 'AbortError');
        if (to) a.src = to;
        return play.call(a);
      });
    };
  }

  // One answer to each media key, not two
  if (navigator.mediaSession) try { navigator.mediaSession.setActionHandler = function () { } } catch (e) { }
  // Samsung: no screen saver over the Quran. The rest of the time it comes on as usual
  if (SAMSUNG) { var kept = false; setInterval(function () {
    if (!!want == kept) return; kept = !!want;
    try { var a = webapis.appcommon, S = a.AppCommonScreenSaverState; a.setScreenSaver(kept ? S.SCREEN_SAVER_OFF : S.SCREEN_SAVER_ON, function () { }, function () { }) } catch (e) { }
  }, 5e3) }

  // Newer than some of these engines
  if (!Element.prototype.replaceChildren) Element.prototype.replaceChildren = function () { this.textContent = ''; this.append.apply(this, arguments) };
})();
