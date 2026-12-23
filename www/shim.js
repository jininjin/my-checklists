// Sign-in, and the small database interface the checklist page uses, on Firebase.
{const $=i=>document.getElementById(i),KEYS=['apiKey','authDomain','projectId','storageBucket','messagingSenderId','appId'];
const readCfg=t=>{const o={};for(const k of KEYS){const m=String(t).match(new RegExp('["\']?'+k+'["\']?\\s*:\\s*["\'`]([^"\'`]+)'));if(m)o[k]=m[1]}return o.apiKey&&o.projectId&&o.appId?o:null};
let cfg=window.FB;if(!cfg)try{cfg=JSON.parse(localStorage.getItem('fb'))}catch{}
let ready;const db=new Promise(r=>ready=r);
window.claude={use:n=>n==='db'?db:Promise.resolve(null)};
const say=t=>{$('gmsg').textContent=t},step=s=>{$('gate').hidden=!s;$('gcfg').hidden=s!=='cfg';$('gin').hidden=s!=='in'};
const ERR={'auth/invalid-credential':'That email and password don’t match.','auth/wrong-password':'That email and password don’t match.','auth/user-not-found':'No account with that email. Press Create account.','auth/email-already-in-use':'You already have an account. Press Sign in.','auth/weak-password':'Use at least 6 characters for the password.','auth/invalid-email':'Check the email address.','auth/network-request-failed':'No connection. You need internet to sign in the first time.','auth/operation-not-allowed':'Turn on Email/Password sign-in in Firebase first.','auth/configuration-not-found':'Turn on Email/Password sign-in in Firebase first.','auth/admin-restricted-operation':'New accounts are turned off for this project.'};
function begin(){
  firebase.initializeApp(cfg);const au=firebase.auth(),fs=firebase.firestore();
  if(window.EMU)au.useEmulator(window.EMU,{disableWarnings:true});
  fs.settings({ignoreUndefinedProperties:true,experimentalAutoDetectLongPolling:true,merge:true});
  fs.enablePersistence({synchronizeTabs:true}).catch(e=>console.warn('offline copy',e.code));
  $('gf').onsubmit=e=>{e.preventDefault();go(e.submitter?.id==='gnew')};
  const go=async mk=>{say('');$('gsi').disabled=$('gnew').disabled=true;try{await au[mk?'createUserWithEmailAndPassword':'signInWithEmailAndPassword']($('gem').value.trim(),$('gpw').value);$('gpw').value=''}catch(e){say(ERR[e.code]||e.message)}$('gsi').disabled=$('gnew').disabled=false};
  $('gfor').onclick=async()=>{const m=$('gem').value.trim();if(!m)return say('Enter your email first.');try{await au.sendPasswordResetEmail(m);say('Check your email for a link to set a new password.')}catch(e){say(ERR[e.code]||e.message)}};
  let was=null;au.onAuthStateChanged(u=>{if(!u){if(was)return location.reload();return step('in')}if(was)return;was=u.uid;step('');$('who').textContent=u.email;$('acct').hidden=false;ready(store(fs,fs.collection('users').doc(u.uid)))});
  $('gout').onclick=async()=>{if($('sync').dataset.wait==='1'&&$('gout').dataset.sure!=='1'){$('gout').dataset.sure='1';$('gout').firstElementChild.textContent='Sign out anyway';$('mmsg').textContent='Some changes haven’t synced yet and would be lost.';return}await au.signOut();try{await fs.terminate();await fs.clearPersistence()}catch{}location.reload()};
}
function store(fs,root){
  // Writes are kept on the device first and sent when there is a connection, so don't wait for the server.
  const send=p=>{p.catch(e=>{console.error(e);$('sync').textContent=e.code==='permission-denied'?'Firebase refused the change. Check the database rules.':'A change couldn’t be saved ('+e.code+').'});return Promise.resolve()};
  // An edit counts as saved once this device's own copy shows it, so nothing flickers in between.
  const waits=new Set,shown=()=>new Promise(r=>{const f=()=>{waits.delete(f);clearTimeout(t);r()},t=setTimeout(f,1000);waits.add(f)});
  const ref=p=>root.collection(p.split('/')[0]).doc(p.split('/')[1]),wrapD=d=>({id:d.id,exists:d.exists,data:()=>d.data(),metadata:d.metadata});
  const fail=(e,er)=>{if(e.code==='permission-denied')$('sync').textContent='Firebase refused access. Check the database rules.';er?.(e)};
  let seeding=0;const seed=async()=>{if(seeding++)return;try{const m=await ref('settings/seeded').get({source:'server'});if(m.exists)return;const s=await fetch('seed.json').then(r=>r.ok?r.json():null).catch(()=>null);if(!s)return;const b=fs.batch();b.set(ref('settings/seeded'),{at:Date.now()});for(const k in s)b.set(ref(k),s[k]);send(b.commit())}catch(e){seeding=0;console.warn(e)}};
  return{doc:p=>({set:d=>send(ref(p).set(d)),update:d=>{send(ref(p).set(d,{merge:true}));return shown()},delete:()=>send(ref(p).delete()),onSnapshot:(f,er)=>ref(p).onSnapshot(s=>f(wrapD(s)),e=>fail(e,er))}),
    collection:c=>({onSnapshot:(f,er)=>root.collection(c).onSnapshot({includeMetadataChanges:true},s=>{const w=s.metadata.hasPendingWrites,off=s.metadata.fromCache;$('sync').dataset.wait=w?'1':'';$('sync').textContent=w?(off?'Offline. Your changes will sync when you’re back online.':'Syncing…'):off?'Offline. Showing the copy on this device.':'Synced';
      if(c==='lists'&&s.empty&&!off)seed();f({docs:s.docs.map(wrapD),empty:s.empty,metadata:s.metadata});if(w||!off)for(const g of[...waits])g()},e=>fail(e,er))})}}
$('gc').onsubmit=e=>{e.preventDefault();const c=readCfg($('gt').value);if(!c)return say('That doesn’t look like the Firebase config. It should include apiKey, projectId and appId.');try{localStorage.setItem('fb',JSON.stringify(c))}catch{}cfg=c;say('');begin()};
$('gchg').onclick=()=>{try{localStorage.removeItem('fb')}catch{}location.reload()};$('gchg').hidden=!!window.FB;
if(cfg)begin();else step('cfg');
// Text or a file shared to the app from ChatGPT and other apps
window.openShared=t=>{let n=0;const k=setInterval(()=>{if(!$('bimp').disabled&&$('gate').hidden){clearInterval(k);if(window.Steps?.paste(t))return;for(const d of document.querySelectorAll('dialog[open]'))d.close();$('bimp').click();$('paste').value=t;const h=(t.match(/^\s*#\s+(.+)$/m)||[])[1];if(h){const o=[...$('into').options].find(o=>o.textContent.trim().toLowerCase()===h.trim().toLowerCase());$('into').value=o?o.value:''}$('paste').dispatchEvent(new Event('input'))}else if(++n>600)clearInterval(k)},200)};
window.goBack=()=>{const x=document.querySelector('.more.x');if(x&&!document.querySelector('dialog[open]')){x.click();return true}const d=[...document.querySelectorAll('dialog[open]')].pop();if(d){if(d.dispatchEvent(new Event('cancel',{cancelable:true})))d.close();return true}return false};
}
