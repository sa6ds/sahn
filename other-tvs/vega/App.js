// Sahn on Fire TVs that run Vega OS. It shows the same page as every other TV, and does the five things a page can't:
// open another app, leave, read a public web page, find a radio station, and say when it's out of sight. ../bridge.js is the other half.
import React, {useEffect, useRef} from 'react';
import {AppState, BackHandler, Linking, View} from 'react-native';
import {useHideSplashScreenCallback, usePreventHideSplashScreen} from '@amazon-devices/react-native-kepler';
import {WebView} from '@amazon-devices/webview';

const PAGE = 'file:///pkg/assets/index.html';
const READS = /^https:\/\/www\.(youtube|rottentomatoes)\.com\//; // the only sites it reads for the page
const UA = 'Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/144.0.0.0 Safari/537.36'; // the stick's own name gets the phone page, without the list

const RADIO = /^https:\/\/stream\.radiojar\.com\/\w+$/;

// This radio service sends listeners on to an http address, which the web view refuses. The same address works over https
const station = url => new Promise((yes, no) => {
  const x = new XMLHttpRequest();
  x.onreadystatechange = () => {
    const to = x.readyState > 1 && x.getResponseHeader('location');
    if (!to) return;
    x.onreadystatechange = null; x.abort(); // the broadcast never ends by itself
    /^https?:\/\/\w+\.radiojar\.com\//.test(to) ? yes(to.replace(/^http:/, 'https:')) : no(to);
  };
  x.onerror = no; x.ontimeout = no; x.timeout = 8e3;
  x.open('GET', url); x.send();
});

export const App = () => {
  const web = useRef(null);
  usePreventHideSplashScreen();
  const ready = useHideSplashScreenCallback();
  const tell = (f, ...a) => web.current?.injectJavaScript(`window.TV&&TV.${f}&&TV.${f}(${a.map(x => JSON.stringify(x)).join(',')});true`);

  useEffect(() => {
    const s = AppState.addEventListener('change', a => tell('away', a !== 'active'));
    return () => s.remove();
  }, []);

  const heard = async e => {
    let m;
    try { m = JSON.parse(e.nativeEvent.data) } catch { return }
    if (m.do === 'leave') return BackHandler.exitApp();
    let r = null;
    try {
      if (m.do === 'open') { await Linking.openURL(m.url); r = true }
      if (m.do === 'read' && READS.test(m.url)) { const p = await fetch(m.url, {headers: {'User-Agent': UA}}); if (p.ok) r = await p.text() }
      if (m.do === 'station' && RADIO.test(m.url)) r = await station(m.url);
    } catch (x) { console.warn('Sahn: ' + m.do + ' ' + m.url + ' ' + x) }
    tell('answer', m.id, r);
  };

  return (
    <View style={{flex: 1, backgroundColor: '#000'}}>
      <WebView
        ref={web}
        style={{flex: 1, backgroundColor: '#000'}}
        source={{uri: PAGE}}
        allowSystemKeyEvents
        domStorageEnabled
        hasTVPreferredFocus
        javaScriptEnabled
        mediaPlaybackRequiresUserAction={false}
        onLoad={ready}
        onMessage={heard}
        onShouldStartLoadWithRequest={r => r.url === PAGE}
      />
    </View>
  );
};
