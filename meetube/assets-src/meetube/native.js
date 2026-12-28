(function(h){
'use strict';
((function(){
var a=typeof document!=='undefined'&&document.documentElement||null;
var b=typeof window!=='undefined'?window:null;
var c=b&&(b.MutationObserver||b.WebKitMutationObserver);
if(!a||!a.style||!c||'objectFit'in a.style){
return null;
}
a.className+=' bd-nofit';
return new c(function(b){
for(var a=0;a<b.length;a++){
var c=b[a].target;
var d=c.getAttribute('src');
c.style.backgroundImage=d?'url("'+d.replace(/[\\"]/g,'\\$&')+'")':'';
}
});
}))();
function toggleClass(a,b,c){
var d=(' '+a.className+' ').indexOf(' '+b+' ')!==-1;
if(c&&!d){
a.className+=' '+b;
}
else if(!c&&d){
a.className=(' '+a.className+' ').replace(' '+b+' ',' ').replace(/^\s+|\s+$/g,'');
}
}
var o=1280;
var p=720;
var B=16;
function outsideBox(g,h,c,d,e,f,a){
var at=function(a,b){
return Math.round(a*10) / 10+'px '+Math.round(b*10) / 10+'px';
};
var arc=function(e,f,g){
var c=[];
for(var b=0;b<=6;b++){
var d=(g-b*15)*Math.PI / 180;
c.push(at(e+a*Math.cos(d),f+a*Math.sin(d)));
}
return c;
};
var i=a>0?
[at(c,d+a)].concat(arc(c+a,f-a,180),arc(e-a,f-a,90),arc(e-a,d+a,0),arc(c+a,d+a,-90)).concat([at(c,d+a)]):
[at(c,d),at(c,f),at(e,f),at(e,d),at(c,d)];
var b=16;
return'polygon(evenodd, '+at(-b,-b)+', '+at(g+b,-b)+', '+at(g+b,h+b)+', '+at(-b,h+b)+', '+at(-b,-b)+', '+i.join(', ')+')';
}
function layoutBox(c){
var b=c.getBoundingClientRect();
var a=(c.startContainer||c).currentCSSZoom;
if(!a||a===1){
return b;
}
return{left:b.left / a,top:b.top / a,right:b.right / a,bottom:b.bottom / a,width:b.width / a,
height:b.height / a};
}
var C=150;
var D='native failed';
var q='native off';
function note(c,d){
var a=window.__meetube;
if(!a){
return;
}
var b=a.playLog||(a.playLog=[]);
b.push([Date.now()-a.start,c,d||'']);
if(b.length>C){
b.shift();
}
}
var r={};
function kindOf(a){
var b=r[a];
if(b===undefined){
var c=hdrOf(a);
b=r[a]=codecKind(a)+(c?' '+c:'');
}
return b;
}
function codecKind(b){
var a= /^([^;]+);\s*codecs="([^.",]+)/.exec(b);
return a?a[1]+' '+(a[2]==='vp09'?'vp9':a[2]):b;
}
function hdrOf(b){
var a= /(?:; eotf=| )(smpte2084|arib-std-b67)$/.exec(b);
return a?a[1]:'';
}
function sameFormat(a,b){
return a===b||a.itag===b.itag&&a.lmt===b.lmt&&a.xtags===b.xtags;
}
var s=0.05;
var E=0.5;
function jumpTarget(e,a,f){
if(a===f){
var h=-1;
var c=-1;
for(var i=0;i<e.length;i++){
var b=e[i];
if(b<=a&&b>h){
h=b;
}
else if(b>a&&b-a<=E&&(c<0||b<c)){
c=b;
}
}
var k=c>=0?c:h;
return k<0?a:k+s;
}
var d=-1;
for(var j=0;j<e.length;j++){
var g=e[j];
var l=Math.abs(g-a);
if((a>f?g>f+1:g<f-1)&&(d<0||l<Math.abs(d-a))){
d=g;
}
}
return d<0?a:d+s;
}
var t=1;
var u=3;
var f=4;
var F=250;
var G=30;
var H=1500;
var I=0.1;
var v=3;
var x=3;
var J=10;
var K=25;
var L=15;
var M=8000;
var N=2;
var O=['protection','expired','network'];
var P=10*60*1000;
var y=3;
var a=null;
var j=0;
var k=0;
var e=0;
var l=0;
var m=0;
var z=0;
function giveUp(c){
var a=c?++z:++m;
var b=a>y?Infinity:Date.now()+P*Math.pow(2,a-1);
if(c){
l=b;
}
else{
k=b;
}
return a>y?'the web view\'s player from here on':'the web view\'s player for '+Math.round((b-Date.now()) / 60000)+' minutes';
}
var c=0;
var i=false;
var b='';
var n='';
var d=null;
var g=[];
function cut(a,c){
var i=a?a.join(' ')||'whole':'';
if(i===n){
return;
}
n=i;
var j=document.documentElement;
var k=document.querySelector('.by-canvas');
for(var l=0;l<g.length;l++){
g[l].style.visibility='';
}
g=[];
var e=!!a&&a.length>0;
var w=e?getComputedStyle(document.body).backgroundColor:'';
toggleClass(j,'by-native',i==='whole');
toggleClass(j,'by-native-box',e);
var f='';
if(a&&e){
var r=a[0]+a[2];
var s=a[1]+a[3];
var x=(' '+c.className+' ').indexOf(' by-player--shorts ')>=0;
f=outsideBox(o,p,a[0],a[1],r,s,x?Math.min(B,a[2] / 2,a[3] / 2):0);
if(!d){
d=document.createElement('div');
d.className='by-native-sheet';
document.body.insertBefore(d,document.body.firstChild);
}
d.style.backgroundColor=w;
d.style.clipPath=f;
var t=document.elementsFromPoint(a[0]+a[2] / 2,a[1]+a[3] / 2);
var y=parseInt(getComputedStyle(c).zIndex,10)||0;
var u=false;
for(var m=0;m<t.length;m++){
var b=t[m];
if(b===c||c.contains(b)){
u=true;
}
else if(u&&b!==d&&b!==k&&b!==document.body&&b!==j&&b.id!=='app'){
var h=layoutBox(b);
var q=getComputedStyle(b);
var z=b.tagName==='IMG'||b.tagName==='CANVAS'||q.backgroundImage!=='none'||
!/^(transparent|rgba\(\d+, \d+, \d+, 0\))$/.test(q.backgroundColor);
if(z&&!(parseInt(q.zIndex,10)>y)&&h.left>=a[0]-1&&h.top>=a[1]-1&&h.right<=r+1&&h.bottom<=s+1){
b.style.visibility='hidden';
g.push(b);
}
}
}
}
if(k){
k.style.clipPath=f;
}
var v=document.getElementById('app');
if(v){
v.style.clipPath=e&&(' '+c.className+' ').indexOf(' by-player--mini ')>=0?f:'';
}
}
function sent(a){
return{url:a.url,mime:a.mime,width:a.width,height:a.height,fps:a.fps,bitrate:a.bitrate,length:a.length,
init:[a.init.start,a.init.end],index:[a.index.start,a.index.end]};
}
function sentProtected(a){
return{url:a.url,mime:a.mime,width:a.width,height:a.height,fps:a.fps,bitrate:a.bitrate,length:0};
}
function sentBySabr(b){
var a=sent(b);
a.url='';
a.itag=b.itag;
a.lmt=b.lmt;
a.xtags=b.xtags;
a.track=b.track||'';
a.drc=!!b.drc;
return a;
}
function indexOf(b,c){
for(var a=0;a<b.length;a++){
if(sameFormat(b[a],c)){
return a;
}
}
return-1;
}
function having(a,b){
return indexOf(a,b)<0?[b].concat(a):a;
}
function audiosOf(b,c){
var a=[];
var add=function(b){
if(b&&b.mime===c&&indexOf(a,b)<0){
a.push(b);
}
};
b.audios.forEach(function(a){
add(a.format);
add(a.stable);
add(a.stereo);
for(var b in a.sounds){
add(a.sounds[b].format);
add(a.sounds[b].stable);
add(a.sounds[b].boost);
}
});
return a;
}
function px(b,c){
var a=parseFloat(b);
return isNaN(a)?c:a;
}
var A=(function(){
function NativeEngine(c,d,a,e,f,g){
this.el=c;
this.shell=d;
this.s=a;
this.onFail=e;
this.ask=f;
this.ahead=g;
this.loaded=function(){return undefined;};
this.edge=0;
this.oldest=0;
this.over=false;
this.head=false;
this.following=true;
this.edgeAt=0;
this.videos=[];
this.audios=[];
this.v=0;
this.a=0;
this.starts=[];
this.pos=0;
this.at=0;
this.playing=false;
this.state=t;
this.given=-1;
this.from=0;
this.to=0;
this.length=0;
this.width=0;
this.height=0;
this.paused=true;
this.seeking=false;
this.meta=false;
this.rate=1;
this.defaultRate=1;
this.muted=false;
this.sound=1;
this.asked=0;
this.dropped=0;
this.frames=0;
this.countedAt=0;
this.decoder='';
this.timer=0;
this.playAt=0;
this.moved=false;
this.late=false;
this.notOwn=false;
this.watcher=null;
this.placed='';
this.shadowed=[];
this.turnedAway=false;
var b=this;
this.ranges={
length:0,
start:function(){return b.from;},
end:function(){return b.to;}
};
this.live=!!a.live;
this.bySabr=!!a.sabr;
this.readahead=a.live?(x-1)*a.live.segment:this.bySabr?J:undefined;
this.over=!!(a.live&&a.live.over);
}
NativeEngine.prototype.lagging=function(){
return!this.live||!this.head;
};
NativeEngine.prototype.load=function(f,h,k){
var e=this.el;
var m=kindOf(f.mime);
var g=this.s.sabr;
var d=this.s.drm;
this.videos=d?[f]:having(this.s.videos.filter(function(a){return kindOf(a.mime)===m;}),f);
this.audios=d?[h]:having(audiosOf(this.s,h.mime),h);
this.v=indexOf(this.videos,f);
this.a=indexOf(this.audios,h);
this.muted=e.muted;
this.sound=e.volume;
this.rate=e.playbackRate||1;
this.defaultRate=e.defaultPlaybackRate||1;
this.length=this.live?0:f.duration||toldLength(this.s);
this.pos=this.from=this.to=k;
if(a){
a.stop();
}
a=this;
i=true;
clearTimeout(c);
c=0;
this.shadow();
var l=d?sentProtected:g?sentBySabr:sent;
this.shell.load(JSON.stringify({key:b,g:++j,at:k,length:this.length,rate:this.rate,volume:this.muted?0:this.sound,ahead:this.ahead,
video:this.videos.map(l),audio:this.audios.map(l),v:this.v,a:this.a,
sabr:g?{url:g.url,config:g.config,client:g.client}:undefined,
drm:d?{cpn:d.cpn,cver:d.cver,ago:Math.max(0,Date.now()-d.at)}:undefined,
live:this.s.live?{segment:this.s.live.segment,dvr:this.s.live.dvr,over:this.over}:undefined,hls:this.s.hls}));
var n=this;
this.watcher=new MutationObserver(function(){n.place();});
this.watcher.observe(e,{attributes:true,attributeFilter:['style']});
this.watcher.observe(e.parentNode,{attributes:true,attributeFilter:['style']});
this.place();
this.later('loadstart');
if(this.length){
this.later('durationchange');
}
};
NativeEngine.prototype.jump=function(a,b,d){
var c=this.s.live;
this.following=false;
this.seek(c?b+Math.round((a-b) / c.segment)*c.segment:d?a:jumpTarget(this.starts,a,b));
};
NativeEngine.prototype.atHead=function(){
return this.head;
};
NativeEngine.prototype.finish=function(){
if(a===this&&this.live&&!this.over){
this.over=true;
this.shell.over();
}
};
NativeEngine.prototype.resume=function(){
var b=this.s.live;
if(a!==this||!b||this.over||!this.moved||!this.edge){
return false;
}
this.following=true;
this.seek(Math.max(this.pos,this.startBehind(this.headNow())));
return true;
};
NativeEngine.prototype.headNow=function(){
return this.edge+Math.max(0,Date.now()-this.edgeAt) / 1000;
};
NativeEngine.prototype.startBehind=function(a){
return a-x*this.s.live.segment;
};
NativeEngine.prototype.keepUp=function(){
var b=this.s.live;
if(!b||this.over||!this.edge){
return;
}
var a=this.headNow();
var c=a-this.pos;
if(c<K){
this.following=true;
}
else if(this.following&&this.startBehind(a)-this.pos>=L){
note('live','caught up from '+Math.round(c / b.segment)+' segments behind the head');
this.seek(this.startBehind(a));
}
};
NativeEngine.prototype.stop=function(){
if(a!==this){
return;
}
a=null;
clearInterval(this.timer);
if(this.watcher){
this.watcher.disconnect();
}
if(this.moved){
e=0;
}
else if(!this.notOwn&&(this.late||this.overdue())&&++e>=(m?1:N)){
note(q,e+(e>1?' starts in a row':' start')+' showed no picture: '+giveUp(false));
e=0;
}
var b=this.shell;
c=setTimeout(function(){
c=0;
b.stop();
},0);
cut(null,this.el.parentNode);
this.unshadow();
};
NativeEngine.prototype.renew=function(d,e,c){
if(this.s.drm){
return false;
}
var g=this.live;
var alike=function(a,b){return g?a.itag===b.itag:sameFormat(a,b);};
var f=this.s.sabr;
if(a!==this||!!f!==!!c||!alike(this.videos[this.v],d)||!alike(this.audios[this.a],e)){
return false;
}
this.videos[this.v]=d;
this.audios[this.a]=e;
if(f&&c){
this.s.sabr=c;
this.shell.renewed(JSON.stringify({url:c.url,config:c.config,client:c.client}),b);
}
else{
this.shell.renew(this.v,d.url,this.a,e.url,b);
}
return true;
};
NativeEngine.prototype.asksAgain=function(){
var a=this.s.sabr;
return this.turnedAway&&!this.live&&!!a&&!a.reloadToken;
};
NativeEngine.prototype.switches=function(a){
return indexOf(this.videos,a)>=0;
};
NativeEngine.prototype.licence=function(a,e,f){
var c=this.s.drm;
var d=this.shell;
if(!c||!this.ask){
return false;
}
this.ask(c,e,f).then(function(c){
d.licensed(a,c,b);
},function(c){
d.licensed(a,c==='network'||c==='http'?'!':'',b);
});
return true;
};
NativeEngine.prototype.switchVideo=function(c,f,g,e){
var d=indexOf(this.videos,c);
if(a===this&&d>=0){
this.videos[this.v=d]=c;
this.shell.pick('v',d,e?0:v,this.addressOf(c),b);
}
};
NativeEngine.prototype.switchAudio=function(c,e){
var d=indexOf(this.audios,c);
if(a===this&&d>=0){
this.audios[this.a=d]=c;
this.shell.pick('a',d,e||v,this.addressOf(c),b);
}
};
NativeEngine.prototype.addressOf=function(a){
return this.s.sabr?'':a.url;
};
NativeEngine.prototype.hold=function(b){
if(a===this&&!this.live){
this.shell.hold(b);
}
};
NativeEngine.prototype.take=function(b){
if(b.dur>0&&Math.abs(b.dur-this.length)>0.01){
this.length=b.dur;
this.fire('durationchange');
}
this.width=b.w;
this.height=b.h;
if(!this.meta&&b.st!==t){
this.meta=true;
this.fire('loadedmetadata');
}
this.dropped=b.dr;
this.frames=b.fr;
this.countedAt=b.t;
if(b.starts){
this.starts=b.starts;
}
if(b.dec){
this.decoder=b.dec;
}
if(b.steps){
note('native start',b.steps);
}
if(b.dl){
for(var c=0;c<b.dl.length;c++){
this.loaded(b.dl[c][0],b.dl[c][1]);
}
}
var d=this.s.sabr;
if(d&&b.url){
d.url=b.url;
}
if(d&&b.token){
d.reloadToken=b.token;
}
this.turnedAway=!!b.stale;
if(b.stale){
this.onFail('expired');
}
if(b.say){
note('native',b.say);
}
if(b.live){
this.oldest=b.live[0];
if(b.live[1]!==this.edge){
this.edgeAt=b.t;
}
this.edge=b.live[1];
this.head=!!b.live[2];
this.over=this.over||!!b.live[3];
}
if(b.stands){
this.onFail('stands');
}
if(a!==this){
return;
}
if(b.err){
this.failed(b.err,b.text||'');
return;
}
if(b.n<this.asked){
return;
}
var k=this.state===f&&!this.seeking;
this.state=b.st;
if(this.given-b.pos-(Date.now()-b.t) / 1000*this.rate>I){
this.given=-1;
}
this.pos=b.pos;
this.at=b.t;
this.from=Math.max(Math.min(this.from,b.pos),b.pos-b.back,0);
var e=Math.max(b.buf,b.pos);
var l=e!==this.to;
this.to=e;
this.ranges.length=e>this.from?1:0;
var i=b.st===u||b.st===f;
var g=false;
if(!b.pw!==this.paused){
this.setPaused(!b.pw);
this.fire(this.paused?'pause':'play');
}
if(this.seeking&&i){
this.seeking=false;
this.fire('seeked');
g=true;
}
if(b.pl&&!this.playing){
this.playing=this.moved=true;
var h=this;
this.timer=setInterval(function(){h.fire('timeupdate');},F);
setTimeout(function(){
if(h.playing){
h.fire('timeupdate');
}
},G);
this.fire('playing');
this.place();
g=true;
this.keepUp();
}
else if(!b.pl&&this.playing){
this.stand();
if(!this.paused&&!this.seeking&&!i){
this.fire('waiting');
}
}
var j=b.st===f&&!k;
if(g||j){
this.fire('timeupdate');
}
if(j){
this.fire('ended');
}
if(l){
this.fire('progress');
}
};
NativeEngine.prototype.stand=function(){
this.playing=false;
this.given=-1;
clearInterval(this.timer);
};
NativeEngine.prototype.failed=function(a,b){
note(D,a+(b?': '+b:''));
this.notOwn=this.notOwn||O.indexOf(a)>=0;
this.stand();
if(a==='player'){
note(q,(this.s.sabr?'the account\'s streams: ':'')+giveUp(!!this.s.sabr));
}
this.onFail(a);
};
NativeEngine.prototype.time=function(){
if(!this.playing){
return this.pos;
}
var a=this.pos+Math.min(H,Math.max(0,Date.now()-this.at)) / 1000*this.rate;
if(this.length>0){
a=Math.min(a,this.length);
}
return this.given=Math.max(a,this.given);
};
NativeEngine.prototype.seek=function(b){
if(a!==this){
return;
}
b=Math.max(0,this.length>0?Math.min(b,this.length):b);
this.stand();
this.pos=this.from=this.to=b;
this.ranges.length=0;
this.seeking=true;
this.shell.seek(b,++this.asked);
this.later('seeking');
};
NativeEngine.prototype.overdue=function(){
return!this.moved&&!this.paused&&Date.now()-this.playAt>=M;
};
NativeEngine.prototype.setPaused=function(a){
this.late=this.late||this.overdue();
this.paused=a;
this.playAt=Date.now();
};
NativeEngine.prototype.play=function(){
if(this.paused&&a===this){
this.setPaused(false);
this.following=false;
this.shell.play(++this.asked);
this.later('play');
}
};
NativeEngine.prototype.pause=function(){
if(!this.paused&&a===this){
this.pos=this.time();
this.stand();
this.setPaused(true);
this.shell.pause(++this.asked);
this.later('pause');
this.later('timeupdate');
}
};
NativeEngine.prototype.setRate=function(a){
if(a>0&&a!==this.rate){
if(this.playing){
this.pos=this.time();
this.at=Date.now();
}
this.rate=a;
this.shell.speed(a);
this.later('ratechange');
}
};
NativeEngine.prototype.setSound=function(a,b){
var c=this.muted?0:this.sound;
this.muted=a;
this.sound=b;
if((a?0:b)!==c){
this.shell.volume(a?0:b);
}
};
NativeEngine.prototype.fire=function(b){
if(a===this){
this.el.dispatchEvent(new Event(b));
}
};
NativeEngine.prototype.later=function(a){
var b=this;
setTimeout(function(){b.fire(a);},0);
};
NativeEngine.prototype.place=function(){
if(a!==this){
return;
}
var c=this.el.style;
var e=this.el.parentNode;
var d=e.style;
var b=d.width?[px(d.left,0),px(d.top,0),px(d.width,0),px(d.height,0)]:[];
var f=px(c.left,0)+(b[0]||0);
var g=px(c.top,0)+(b[1]||0);
var h=px(c.width,b.length?b[2]:o);
var i=px(c.height,b.length?b[3]:p);
if(!b.length&&c.width&&(' '+e.className+' ').indexOf(' by-player--shorts ')>=0){
b=[f,g,h,i];
}
var j=c.display!=='none'&&d.visibility!=='hidden';
var k=c.objectFit==='fill';
var l=f+' '+g+' '+h+' '+i+' '+j+' '+b.join(' ')+' '+k;
if(l!==this.placed){
this.placed=l;
cut(j?b:null,e);
if(this.shell.stretch){
this.shell.stretch(k);
}
this.shell.box(f,g,h,i,j);
}
};
NativeEngine.prototype.shadow=function(){
var a=this;
var nothing=function(){return undefined;};
var all={
currentTime:{get:function(){return a.time();},set:function(b){a.seek(b);}},
paused:{get:function(){return a.paused;}},
seeking:{get:function(){return a.seeking;}},
ended:{get:function(){return a.state===f&&!a.seeking;}},
duration:{get:function(){return a.length||NaN;}},
readyState:{get:function(){return a.state===u||a.state===f?4:a.meta?1:0;}},
buffered:{get:function(){return a.ranges;}},
playbackRate:{get:function(){return a.rate;},set:function(b){a.setRate(b);}},
defaultPlaybackRate:{get:function(){return a.defaultRate;},set:function(b){a.defaultRate=b;}},
muted:{get:function(){return a.muted;},set:function(b){a.setSound(!!b,a.sound);}},
volume:{get:function(){return a.sound;},set:function(b){a.setSound(a.muted,b);}},
videoWidth:{get:function(){return a.width;}},
videoHeight:{get:function(){return a.height;}},
error:{get:function(){return null;}},
play:{value:function(){a.play();}},
pause:{value:function(){a.pause();}},
load:{value:nothing},
getVideoPlaybackQuality:{value:function(){return{droppedVideoFrames:a.dropped,totalVideoFrames:a.frames,creationTime:a.countedAt};}}
};
this.shadowed=Object.keys(all);
for(var c=0;c<this.shadowed.length;c++){
var b=all[this.shadowed[c]];
b.configurable=true;
if(b.get&&!b.set){
b.set=nothing;
}
Object.defineProperty(this.el,this.shadowed[c],b);
}
};
NativeEngine.prototype.unshadow=function(){
var b=this.el;
for(var a=0;a<this.shadowed.length;a++){
delete b[this.shadowed[a]];
}
this.el.muted=this.muted;
this.el.volume=this.sound;
this.el.defaultPlaybackRate=this.defaultRate;
this.el.playbackRate=this.rate;
};
return NativeEngine;
}());
function toldLength(b){
for(var a=0;a<b.videos.length;a++){
if(b.videos[a].duration>0){
return b.videos[a].duration;
}
}
return 0;
}
function install(){
var w=window;
var d=w.MeeTubeVideo;
var e=window.CSS;
if(!d||!e||!e.supports||!e.supports('clip-path','polygon(evenodd, 0 0, 1px 0, 1px 1px)')){
return;
}
d.stop();
var f=typeof d.licensed==='function';
var usable=function(a){
return!!b&&a>=k;
};
w.MeeTubeNative={
engine:function(a,b,c,e,f){
return new A(a,d,b,c,e,f);
},
near:function(a){
d.near(a,b);
},
free:function(){
if(i){
i=false;
clearTimeout(c);
c=0;
d.free();
}
},
plays:function(a){
var b=Date.now();
return usable(b)&&!(a.sabr&&b<l)&&(!a.drm||f)&&(!!a.live||toldLength(a)>0);
},
get drm(){
return f&&usable(Date.now());
},
licence:function(e,c,f,g){
if(!(a&&e===j&&a.licence(c,f,g))){
d.licensed(c,'',b);
}
},
take:function(b){
if(a&&b.g===j){
a.take(b);
}
},
unlock:function(a){
b=a;
}
};
d.hello();
}
function reset(){
if(a){
a.stop();
}
clearTimeout(c);
c=e=m=z=k=l=0;
i=false;
b='';
n='';
d=null;
g=[];
}
if(typeof window!=='undefined'){
install();
}
h.NativeEngine=A;
h.install=install;
h.reset=reset;
return h;
})({});
