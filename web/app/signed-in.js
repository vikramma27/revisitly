// Google sends the small window back here. Only pages of this same address can hear the channel.
const said = location.hash.slice(1) || location.search.slice(1); history.replaceState(null, '', location.pathname);
if (said) { const line = new BroadcastChannel('revisitly-google'); line.postMessage(said); setTimeout(() => { line.close(); window.close(); }, 150); }
