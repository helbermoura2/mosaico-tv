(function(){
'use strict';
function android(){
return window.MeeTubeAndroid||null;
}
var l='meetube.v1.';
var L=['youtube.prefs','youtube.recentSearches','youtube.lastVideo','youtube.looked','youtube.channelCaptions',
'youtube.reminders','youtube.channelSpeeds','youtube.videoSpeeds','youtube.homeCards','youtube.lounge','youtube.deviceId','youtube.localLists'];
var m='meetube.copy';
var b=null;
var e='';
function load(b){
var a=loadRaw(b);
try{
return a?JSON.parse(a):null;
}
catch(a){
return null;
}
}
function loadRaw(a){
try{
return window.localStorage.getItem(l+a);
}
catch(a){
return null;
}
}
function inCopy(a){
if(a.indexOf(l)!==0){
return false;
}
return under(a.slice(l.length),L);
}
function under(c,b){
for(var a=0;a<b.length;a++){
if(c===b[a]||c.indexOf(b[a]+'.')===0){
return true;
}
}
return false;
}
function takeCopy(){
var g=typeof window==='undefined'?null:android();
b=g&&g.keep&&g.kept?g:null;
if(!b){
return;
}
e=window.location.hash.slice(1);
var h=Object.prototype.hasOwnProperty;
var a;
var c;
try{
var d=window.localStorage;
var f=JSON.parse(b.kept(e)||'{}');
if(!h.call(f,m)){
for(c=0;c<d.length;c++){
a=d.key(c);
if(a&&inCopy(a)){
b.keep(a,d.getItem(a),e);
}
}
b.keep(m,'1',e);
return;
}
for(c=d.length-1;c>=0;c--){
a=d.key(c);
if(a&&!h.call(f,a)&&inCopy(a)){
d.removeItem(a);
}
}
for(a in f){
if(!h.call(f,a)||a===m){
continue;
}
if(!inCopy(a)){
b.keep(a,null,e);
}
else if(d.getItem(a)!==f[a]){
try{
d.setItem(a,f[a]);
}
catch(c){
b.keep(a,null,e);
}
}
}
}
catch(a){
}
}
takeCopy();
var M=[
{code:'en',name:'English'},
{code:'af',name:'Afrikaans'},
{code:'az',name:'Az\u0259rbaycan'},
{code:'id',name:'Bahasa Indonesia'},
{code:'ms',name:'Bahasa Malaysia'},
{code:'bs',name:'Bosanski'},
{code:'ca',name:'Catal\u00e0'},
{code:'cs',name:'\u010ce\u0161tina'},
{code:'da',name:'Dansk'},
{code:'de',name:'Deutsch'},
{code:'et',name:'Eesti'},
{code:'es',name:'Espa\u00f1ol'},
{code:'eu',name:'Euskara'},
{code:'fil',name:'Filipino'},
{code:'fr',name:'Fran\u00e7ais'},
{code:'gl',name:'Galego'},
{code:'hr',name:'Hrvatski'},
{code:'zu',name:'IsiZulu'},
{code:'is',name:'\u00cdslenska'},
{code:'it',name:'Italiano'},
{code:'sw',name:'Kiswahili'},
{code:'lv',name:'Latvie\u0161u valoda'},
{code:'lt',name:'Lietuvi\u0173'},
{code:'hu',name:'Magyar'},
{code:'nl',name:'Nederlands'},
{code:'no',name:'Norsk'},
{code:'uz',name:'O\u2018zbek'},
{code:'pl',name:'Polski'},
{code:'pt-PT',name:'Portugu\u00eas'},
{code:'pt',name:'Portugu\u00eas (Brasil)'},
{code:'ro',name:'Rom\u00e2n\u0103'},
{code:'sq',name:'Shqip'},
{code:'sk',name:'Sloven\u010dina'},
{code:'sl',name:'Sloven\u0161\u010dina'},
{code:'sr-Latn',name:'Srpski'},
{code:'fi',name:'Suomi'},
{code:'sv',name:'Svenska'},
{code:'vi',name:'Ti\u1ebfng Vi\u1ec7t'},
{code:'tr',name:'T\u00fcrk\u00e7e'},
{code:'be',name:'\u0411\u0435\u043b\u0430\u0440\u0443\u0441\u043a\u0430\u044f'},
{code:'bg',name:'\u0411\u044a\u043b\u0433\u0430\u0440\u0441\u043a\u0438'},
{code:'ky',name:'\u041a\u044b\u0440\u0433\u044b\u0437\u0447\u0430'},
{code:'kk',name:'\u049a\u0430\u0437\u0430\u049b \u0422\u0456\u043b\u0456'},
{code:'mk',name:'\u041c\u0430\u043a\u0435\u0434\u043e\u043d\u0441\u043a\u0438'},
{code:'mn',name:'\u041c\u043e\u043d\u0433\u043e\u043b'},
{code:'ru',name:'\u0420\u0443\u0441\u0441\u043a\u0438\u0439'},
{code:'sr',name:'\u0421\u0440\u043f\u0441\u043a\u0438'},
{code:'uk',name:'\u0423\u043a\u0440\u0430\u0457\u043d\u0441\u044c\u043a\u0430'},
{code:'el',name:'\u0395\u03bb\u03bb\u03b7\u03bd\u03b9\u03ba\u03ac'},
{code:'iw',name:'\u05e2\u05d1\u05e8\u05d9\u05ea'},
{code:'ur',name:'\u0627\u0631\u062f\u0648'},
{code:'ar',name:'\u0627\u0644\u0639\u0631\u0628\u064a\u0629'},
{code:'fa',name:'\u0641\u0627\u0631\u0633\u06cc'},
{code:'hi',name:'\u0939\u093f\u0928\u094d\u0926\u0940'},
{code:'bn',name:'\u09ac\u09be\u0982\u09b2\u09be'},
{code:'th',name:'\u0e20\u0e32\u0e29\u0e32\u0e44\u0e17\u0e22'},
{code:'zh-CN',name:'\u4e2d\u6587 (\u7b80\u4f53)'},
{code:'zh-TW',name:'\u4e2d\u6587 (\u7e41\u9ad4)'},
{code:'zh-HK',name:'\u4e2d\u6587 (\u9999\u6e2f)'},
{code:'ja',name:'\u65e5\u672c\u8a9e'},
{code:'ko',name:'\ud55c\uad6d\uc5b4'}
];
var N='youtube.language';
var c=known((load(N)||'en').replace(/^zh-Hans$/,'zh-CN'));
var n=c==='en'?{}:readJson('lang/'+c+'.json')||{};
var O=rightToLeft();
if(O){
document.documentElement.className+=' by-rtl';
document.documentElement.lang=c;
}
var P= /^[^A-Za-z\u00c0-\u024f\u0590-\u08ff\ufb1d-\ufdff\ufe70-\ufefc{]*[A-Za-z\u00c0-\u024f{][\s\S]*[\u0590-\u08ff\ufb1d-\ufdff\ufe70-\ufefc]/;
if(rightToLeft()){
markFromTheRight();
}
function markFromTheRight(){
for(var b in n){
var a=n[b];
n[b]=a.indexOf('|')<0?fromTheRight(a):a.split('|').map(fromTheRight).join('|');
}
}
function fromTheRight(a){
return P.test(a)?'\u200f'+a:a;
}
function known(a){
return M.some(function(b){return b.code===a;})?a:'en';
}
function readJson(c){
try{
var a=new XMLHttpRequest();
a.open('GET',c,false);
a.send();
var b=JSON.parse(a.responseText);
return b&&typeof b==='object'?b:null;
}
catch(a){
return null;
}
}
function rightToLeft(){
return c==='ar'||c==='fa'||c==='iw'||c==='ur';
}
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
var Q=0;
var a=(function(){
function Keeper(a,b,c,d){
this.ms=a;
this.count=b;
this.copies=c;
this.kept=[];
}
Keeper.prototype.get=function(a,b){
return this.taken(this.entry(a,this.kind(b)));
};
Keeper.prototype.getJson=function(a,b){
return this.taken(this.entry(a,b));
};
Keeper.prototype.aheadJson=function(a,b){
this.entry(a,b).then(null,function(){return undefined;});
};
Keeper.prototype.forget=function(){
this.kept=[];
};
Keeper.prototype.touch=function(b){
var a=this.use(b);
return a?a.n:0;
};
Keeper.prototype.has=function(a){
return!!this.find(a);
};
Keeper.prototype.find=function(a){
this.prune();
return this.kept.filter(function(b){return b.key===a;})[0];
};
Keeper.prototype.drop=function(a){
this.kept=this.kept.filter(function(b){return b.key!==a;});
};
Keeper.prototype.kind=function(a){
return this.copies?function(){return a().then(function(a){return JSON.stringify(a);});}:a;
};
Keeper.prototype.taken=function(a){
return this.copies?a.then(function(a){return JSON.parse(a);}):a;
};
Keeper.prototype.use=function(b){
var a=this.find(b);
if(a){
this.kept.splice(this.kept.indexOf(a),1);
this.kept.push(a);
}
return a;
};
Keeper.prototype.entry=function(b,e){
var c=this;
var d=this.use(b);
if(d){
return d.value;
}
var a={key:b,at:Date.now(),n:++Q,value:e()};
this.kept.push(a);
if(this.kept.length>this.count){
this.kept.shift();
}
a.value.then(null,function(){
c.kept=c.kept.filter(function(b){return b!==a;});
});
return a.value;
};
Keeper.prototype.prune=function(){
var a=this;
var b=Date.now();
this.kept=this.kept.filter(function(c){return b-c.at<a.ms;});
};
return Keeper;
}());
function dataJson(a){
if(a&&typeof a==='object'){
dropTracking(a);
}
return JSON.stringify(a);
}
function dropTracking(a){
if(a.clickTrackingParams!==undefined){
delete a.clickTrackingParams;
}
if(a.trackingParams!==undefined){
delete a.trackingParams;
}
if(a.loggingDirectives!==undefined){
delete a.loggingDirectives;
}
for(var b in a){
if(a[b]&&typeof a[b]==='object'){
dropTracking(a[b]);
}
}
}
var R=60*60*1000;
var o=5*60*1000;
var S= /^PL4fGSI1pDJn/;
var T=['clearWatchHistoryEndpoint','clearSearchHistoryEndpoint'];
new a(R,24,true,true);
new a(o,40,true,true);
new a(o,16,true,true);
new a(o,16,true,true);
function subscriptionsOf(c){
var d=[];
var a='';
try{
var e=true;
(get(c,'contents','tvBrowseRenderer','content','tvSecondaryNavRenderer','sections')||[]).forEach(function(b){
(get(b,'tvSecondaryNavSectionRenderer','tabs')||[]).forEach(function(f){
var b=f&&f.tabRenderer;
var c=b&&pageOf(b.endpoint);
if(b&&!c){
e=false;
a=a||text(b.title);
}
if(b&&b.thumbnail&&c){
d.push({title:text(b.title),picture:picture(b.thumbnail),fresh:get(b,'presentationStyle','style')==='NEW_CONTENT',
recent:e,page:c,channel:channelOf$1(b,c)});
}
});
});
}
catch(a){
}
var b=rowsOf(c);
b.channels=d;
if(a){
b.channelsLabel=a;
}
delete b.tabs;
return b;
}
function channelOf$1(b,c){
var a= /^UC[\w-]{20,}$/.test(b.tabIdentifier||'')?b.tabIdentifier:'';
if(!a&&c.params){
var d= /UC[\w-]{22}/.exec(paramBytes(c.params));
a=d?d[0]:'';
}
return a?{browseId:a}:null;
}
function paramBytes(a){
try{
return atob(decodeURIComponent(a||'').replace(/-/g,'+').replace(/_/g,'/'));
}
catch(a){
return'';
}
}
function liveNamed(c,b){
var squeeze=function(a){
return a.toLowerCase().replace(/[\s!-\/:-@\[-`{-~\u2000-\u2bff\ufe0f\ud800-\udfff]+/g,'');
};
var d=squeeze(b.title);
var a=[];
c.shelves.forEach(function(c){
a=a.concat(c.videos.filter(function(a){return!!a.live&&a.id!==b.id;}));
});
return a.filter(function(a){return a.channel===b.channel&&squeeze(a.title)===d;})[0]||
(a.length===1?a[0]:undefined);
}
function moreOf(a){
return rowsOf(a&&a.continuationContents);
}
function rowsOf(i){
var b={title:'',shelves:[],next:''};
var e={title:'',videos:[]};
walk(i,e,b);
if(e.videos.length){
b.shelves.unshift(e);
}
var d=[];
var f='';
var g=false;
for(var h=0;h<b.shelves.length;h++){
var a=b.shelves[h];
var c=d[d.length-1];
if(!a.videos.length||a.shorts){
f=f||a.next||'';
}
if(!a.videos.length){
continue;
}
g=g||!a.shorts;
if(!a.title&&!a.grid&&!a.shorts&&c&&!c.title&&!c.grid&&!c.shorts){
c.videos=c.videos.concat(a.videos);
c.next=a.next||c.next;
}
else{
a.style=a.style||a.videos[0].style;
d.push(a);
}
}
b.shelves=apartShorts(d);
if(!g){
b.next=b.next||f;
}
return b;
}
function apartShorts(c){
var b=null;
var i=false;
for(var f=0;f<c.length;f++){
var a=c[f];
var d=0;
for(var g=0;g<a.videos.length;g++){
d+=a.videos[g].short?1:0;
}
if(d&&d===a.videos.length){
a.shorts=true;
a.style='short';
}
if(a.shorts){
b=b||a;
}
else if(d){
i=true;
}
}
if(!i){
return c;
}
var h=[];
var e=[];
c.forEach(function(a){
h.push(a);
if(a.shorts||!a.videos.some(isShort)){
return;
}
var c=a.videos.filter(isShort);
a.videos=a.videos.filter(function(a){return!a.short;});
if(a.style==='short'){
a.style=a.videos[0].style;
}
if(a.grid){
return;
}
if(b){
e=e.concat(c);
}
else{
h.push({title:'',videos:c,shorts:true,style:'short'});
}
});
if(b&&e.length){
var j={};
b.videos=e.concat(b.videos).filter(function(a){
var b=!j[a.id];
j[a.id]=true;
return b;
});
}
return h;
}
function isShort(a){
return!!a.short;
}
function walk(e,f,b){
if(!e||typeof e!=='object'){
return;
}
if(e instanceof Array){
for(var i=0;i<e.length;i++){
walk(e[i],f,b);
}
return;
}
for(var c in e){
var a=e[c];
if(c==='shelfRenderer'){
var d={title:shelfTitle(a),videos:[]};
if(a.tvhtml5ShelfRendererType==='TVHTML5_SHELF_RENDERER_TYPE_SHORTS'){
d.shorts=true;
d.style='short';
}
var g=get(a,'headerRenderer','shelfHeaderRenderer','avatarLockup','avatarLockupRenderer');
var j=text(get(g,'subtitle'))||text(get(a,'headerRenderer','shelfHeaderRenderer','subtitle'));
if(j){
d.subtitle=j;
}
if(get(g,'thumbnail')){
d.icon=picture(get(g,'thumbnail'));
}
if((get(g,'title','runs')||[]).length>=2||d.icon&& /^UC/.test(get(a,'endpoint','browseEndpoint','browseId')||'')){
d.topic=true;
}
b.shelves.push(d);
walk(a.content,d,b);
}
else if(c==='gridRenderer'||c==='gridContinuation'||c==='playlistVideoListRenderer'||c==='playlistVideoListContinuation'){
var k={title:'',videos:[],grid:true,next:nextOf(a)};
b.shelves.push(k);
if(c==='playlistVideoListRenderer'&&a.playlistId){
b.playlistId=a.playlistId;
b.chart=S.test(a.playlistId)||undefined;
}
walk(a,k,b);
}
else if(c==='horizontalListRenderer'||c==='horizontalListContinuation'){
f.next=nextOf(a);
walk(a,f,b);
}
else if(c==='sectionListRenderer'||c==='sectionListContinuation'){
b.next=nextOf(a)||b.next;
walk(a,f,b);
}
else if(c==='tvSecondaryNavRenderer'){
b.title=b.title||text(a.title);
var l=b.tabs=[];
var h=null;
(a.sections||[]).forEach(function(a){
(get(a,'tvSecondaryNavSectionRenderer','tabs')||[]).forEach(function(g){
var a=g.tabRenderer||{};
var c=get(a,'content','tvSurfaceContentRenderer');
var d={title:text(a.title),chosen:!!a.selected,token:get(c,'continuation','reloadContinuationData','continuation')||''};
if(get(a,'icon','iconType')){
d.icon=a.icon.iconType;
}
l.push(d);
if(c&&c.content){
h=h||d;
var e=text(get(c,'header','tvSurfaceHeaderRenderer','avatar','avatarLockupRenderer','subtitle'));
if(e){
b.handle=e;
}
walk(c.content,f,b);
}
});
});
if(h&&!l.some(function(a){return a.chosen;})){
h.chosen=true;
}
}
else if(c==='tvSurfaceHeaderRenderer'||c==='entityMetadataRenderer'||c==='channelHeaderRenderer'){
b.title=b.title||text(a.title);
var m=c!=='channelHeaderRenderer'&&!b.buttons?(a.buttons||[]).map(pageButton).filter(function(a){return!!a;}):[];
if(m.length){
b.buttons=m;
}
if(c==='entityMetadataRenderer'&&a.bylines){
b.side={byline:lineText(a.bylines[0]),private:all(a.bylines[0],'iconType').indexOf('PRIVACY_PRIVATE')>=0,count:countOf(a.bylines[0])};
}
}
else if(c==='genericPromoRenderer'){
b.empty=b.empty||text(a.bodyText);
}
else if(c==='feedNudgeRenderer'){
b.nudge=b.nudge||nudgeOf(a);
}
else if(c==='tileRenderer'||c==='lockupViewModel'){
var n=tileVideo(c,a);
if(n){
f.videos.push(n);
}
}
else if(c!=='continuations'){
walk(a,f,b);
}
}
}
function nudgeOf(a){
var b=[a.primaryButton,a.secondaryButton].map(function(a){return a&&a.buttonRenderer;})
.filter(function(a){return a&&a.command;});
return{
title:text(a.title),subtitle:text(a.subtitle),or:text(get(a,'neutralButton','buttonRenderer','text')),
buttons:b.map(function(a){return{text:text(a.text),command:a.command};})
};
}
function nextOf(a){
return get((a.continuations||[])[0],'nextContinuationData','continuation')||'';
}
function shelfTitle(a){
var b=get(a,'headerRenderer','shelfHeaderRenderer')||get(a,'headerRenderer','heroCarouselHeaderRenderer','header','shelfHeaderRenderer');
return(text(get(b,'title'))||text(get(b,'avatarLockup','avatarLockupRenderer','title'))).trim();
}
function handleOf(a){
if(typeof a!=='string'||!/^\/@/.test(a)){
return'';
}
try{
return decodeURIComponent(a.slice(1));
}
catch(b){
return a.slice(1);
}
}
function pageOf(b){
var a=get(b,'browseEndpoint');
return a&&a.browseId?(a.params?{browseId:a.browseId,params:a.params}:{browseId:a.browseId}):null;
}
function itemsOf(b){
var a=[];
(function walk(c){
if(!c||typeof c!=='object'){
return;
}
for(var d in c){
var b=c[d];
if(d==='menuServiceItemRenderer'||d==='menuNavigationItemRenderer'){
a.push({title:text(b.text),command:b.serviceEndpoint||b.navigationEndpoint||b.command});
}
else if(d==='listItemViewModel'){
a.push({title:text(b.title),command:get(b,'rendererContext','commandContext','onTap','innertubeCommand')});
}
else{
walk(b);
}
}
})(b);
return a.filter(function(a){return a.title&&a.command;});
}
function menuOf(a){
return dataJson(menuParts(a));
}
function menuParts(a){
var b=first(a,'menuRenderer');
return b?{items:itemsOf(b)}:a;
}
var t=1920;
var g=0;
function setWindowWidth(a){
t=a;
}
function tilePx(a){
return Math.round((352)*Math.max(1,screenWidth() / 1280));
}
function screenWidth(){
if(typeof window==='undefined'){
return t;
}
if(!g){
g=window.innerWidth;
window.addEventListener('resize',function(){g=window.innerWidth;});
}
return g;
}
function picture(h,g,i){
var b=sizesOf(h);
var a=null;
var e=null;
for(var d=0;d<b.length;d++){
var f=+b[d].width||0;
if(f>=(i||tilePx())&&(!a||f<a.width)){
a=b[d];
}
if(f&&(!e||f>e.width)){
e=b[d];
}
}
a=a||e||b[b.length-1];
var c=a?String(a.url||''):'';
c=c.indexOf('//')===0?'https:'+c:c;
return g?sized(c,g):c;
}
function sizesOf(a){
return(a&&(a.thumbnails||a.sources))||[];
}
function withPicture(b,c){
b.image=picture(c);
var a=0;
sizesOf(c).forEach(function(b){a=Math.max(a,+b.width||0);});
var d=a&&a<tilePx()? /^https:\/\/i\.ytimg\.com\/vi\/([\w-]{11})\/(?:mq|hq)default\.jpg/.exec(b.image):null;
if(d){
b.imageOf={id:d[1],width:a};
}
return b;
}
function sized(a,b){
return a.replace(/=s\d+/,'=s'+b);
}
var p=['',''];
function argb(b){
var a=b>>>0;
return'rgba('+(a>>>16&255)+', '+(a>>>8&255)+', '+(a&255)+', '+((a>>>24&255) / 255).toFixed(2)+')';
}
var U={LIVE:'live',PLAYLISTS:'playlist',MIX:'mix'};
var V={TILE_STYLE_YTLR_DEFAULT:true,TILE_STYLE_YTLR_CAROUSEL:true};
var W={TILE_STYLE_YTLR_SQUARE:'square',TILE_STYLE_YTLR_GAME:'game',TILE_STYLE_YTLR_VERTICAL_LIST:'list',
TILE_STYLE_YTLR_VERTICAL_LIST_TRACK:'list',TILE_STYLE_YTLR_ROUND:'round',TILE_STYLE_YTLR_SHORTS:'short'};
var X=180;
function shortOf$1(e,h,i,j,c,f,g){
if(!e){
return null;
}
var a={short:true,id:e,title:h,channel:i,length:'',info:j,style:'short'};
for(var b=0;b<c.length&&!a.image;b++){
var d=sizesOf(c[b])[0];
if(d&&+d.height>+d.width){
a.image=picture(c[b],0,Math.round(X*Math.max(1,screenWidth() / 1280)));
}
}
if(f){
a.menu=menuOf(f);
}
if(g){
a.sequence=String(g);
}
return a;
}
function pressChannel(c){
var a=text(get(first(c,'showMenuCommand'),'subtitle'));
var b=a.indexOf(' \u2022 ');
return b>0?a.slice(0,b):a;
}
function tileVideo(c,b){
try{
var a=c==='tileRenderer'?fromTile(b):fromLockup(b);
return a&&!a.page&&!a.title&&!a.info?null:a;
}
catch(a){
return null;
}
}
function fromTile(a){
var g=get(a,'header','tileHeaderRenderer');
var n=get(a,'header','trackTileHeaderRenderer');
var j=get(g,'thumbnailOverlays')||[];
var e=get(a,'metadata','tileMetadataRenderer')||spotlight(a)||j.map(function(a){return a.tileMetadataRenderer;})
.filter(function(a){return!!a;})[0];
var c=(get(e,'lines')||get(e,'bylines')||[]).map(lineText);
var h='';
var f=0;
var o=false;
var q=false;
var r=false;
var k='';
var s=false;
j.forEach(function(a){
h=h||text(get(a,'thumbnailOverlayTimeStatusRenderer','text'));
o=o||get(a,'thumbnailOverlayTimeStatusRenderer','style')==='LIVE';
q=q||get(a,'thumbnailOverlayTimeStatusRenderer','style')==='UPCOMING';
var b=get(a,'thumbnailOverlayTimeStatusRenderer','icon','iconType');
r=r||b==='AUDIO';
k=k||U[b]||'';
s=s||!!a.thumbnailOverlayStackingEffectRenderer;
f=f||+get(a,'thumbnailOverlayResumePlaybackRenderer','percentDurationWatched')||0;
});
var l=get(a,'onSelectCommand','reelWatchEndpoint');
if(a.contentType==='TILE_CONTENT_TYPE_SHORTS'||l){
var t=shortOf$1(get(l,'videoId')||a.contentId,text(get(e,'title')),c.length>1?c[0]:pressChannel(a.onLongPressCommand),c.length>1?c[1]:c[0]||'',[get(g,'thumbnail'),get(l,'thumbnail')],a.onLongPressCommand,get(l,'sequenceParams'));
if(t&&f){
t.progress=f / 100;
}
return t;
}
var i=W[a.style]||'';
var u=get(a,'onSelectCommand','browseEndpoint');
var w=!!u&& /^MV/.test(u.browseId||'');
if(a.contentType!=='TILE_CONTENT_TYPE_VIDEO'||u&&!w&&!duration(h)){
var m=pageOf(a.onSelectCommand);
var B=get(e,'title')||get(j[0],'tileMetadataRenderer','title');
var d=m?withPicture({id:m.browseId+(m.params||''),title:text(B),channel:c[0]||'',length:h,
info:c[1]||'',page:m},get(g,'thumbnail')):null;
if(d&&i){
d.style=i;
d.round=i==='round'||undefined;
}
if(d&&k){
d.labelIcon=k;
}
if(d&&s){
d.stack=p;
j.forEach(function(a){
for(var b in a){
if(a[b]&&a[b].lowerStackColor){
d.stack=[argb(a[b].lowerStackColor),argb(a[b].upperStackColor)];
}
}
});
}
return d;
}
var v=a.contentId||get(a,'onSelectCommand','watchEndpoint','videoId');
if(!v){
return null;
}
var b=n?{id:v,title:text(n.title),channel:pressChannel(a.onLongPressCommand),length:duration(text(n.duration)),info:''}:
{id:v,title:text(get(e,'title')),channel:c[0]||'',length:duration(h),info:c[1]||''};
var x=(get(e,'lines')||[])[1];
var y=lineBadges(x);
if(y.length){
b.badges=y;
}
if(membersOnly(get(e,'lines'))){
b.members=true;
}
var z=(get(x,'lineRenderer','items')||[]).map(function(a){
return get(a,'lineItemRenderer','badge','metadataBadgeRenderer');
}).filter(function(a){return a&&a.style==='BADGE_STYLE_TYPE_YPC';})[0];
if(z){
b.offer=text(z.label);
}
if(q){
b.upcoming=true;
}
if(o){
b.live=true;
b.labelIcon='live';
}
if(r){
b.audio=true;
}
if(i){
b.style=i;
}
else if(a.style&&!V[a.style]){
b.newStyle=a.style;
}
if(w){
b.movie=true;
}
if(get(a,'styling','headerAspectRatio')==='TILE_HEADER_ASPECT_RATIO_POSTER'){
b.style='poster';
b.poster=picture(get(g,'thumbnail'));
b.wide=picture(get(g,'onFocusThumbnail'));
}
if(a.onLongPressCommand){
b.menu=menuOf(a.onLongPressCommand);
}
if(f){
b.progress=f / 100;
}
var A=+get(a,'onSelectCommand','watchEndpoint','startTimeSeconds');
if(A>0){
b.start=A;
}
return b;
}
function spotlight(d){
var b=get(d,'onFocusCommand','commandExecutorCommand','commands')||[];
for(var a=0;a<b.length;a++){
var c=get(b[a],'updateCarouselHeaderCommand','spotlight','entityMetadataRenderer');
if(c){
return c;
}
}
return null;
}
function fromLockup(a){
var f=get(a,'metadata','lockupMetadataViewModel');
var d=(get(f,'metadata','contentMetadataViewModel','metadataRows')||[]).map(function(a){
return(a.metadataParts||[]).map(function(a){
return text(a.text);
}).join(' \u2022 ');
});
var k=get(a,'rendererContext','commandContext','onTap','innertubeCommand');
var e=get(k,'watchEndpoint');
var g=get(a,'contentImage','thumbnailViewModel')||get(a,'contentImage','collectionThumbnailViewModel','primaryThumbnail','thumbnailViewModel');
var h=get(k,'reelWatchEndpoint');
var i=get(a,'rendererContext','commandContext','onLongPress');
if(a.contentType==='LOCKUP_CONTENT_TYPE_SHORT'||h){
return shortOf$1(a.contentId||get(h,'videoId'),text(get(f,'title')),d[0]||pressChannel(i),d[1]||'',[get(g,'image'),get(h,'thumbnail')],i,get(h,'sequenceParams'));
}
var l=a.contentType==='LOCKUP_CONTENT_TYPE_PLAYLIST'&&e&&e.videoId?e.videoId:'';
var s=(a.contentType==='LOCKUP_CONTENT_TYPE_VIDEO'||a.contentType==='LOCKUP_CONTENT_TYPE_MUSIC')&&a.contentId;
if(!s&&!l){
var j=pageOf(k);
var c=j?withPicture({id:j.browseId+(j.params||''),title:text(get(f,'title')),channel:'',length:'',
info:'',page:j},get(g,'image')):null;
var r=get(a,'contentImage','collectionThumbnailViewModel');
if(c&&r){
c.stack=p;
(get(r,'primaryThumbnail','thumbnailViewModel','overlays')||[]).forEach(function(a){
(get(a,'thumbnailOverlayBadgeViewModel','thumbnailBadges')||[]).forEach(function(a){
c.length=c.length||text(get(a,'thumbnailBadgeViewModel','text'));
});
});
}
if(c&&get(a,'contentImage','thumbnailViewModel','styling','isCircular')){
c.round=true;
c.channel=d[0]||'';
c.info=d[1]||'';
}
return c;
}
var m='';
var n=false;
var o=false;
var q=false;
(get(g,'overlays')||[]).forEach(function(a){
var b=get(a,'thumbnailBottomOverlayViewModel','badges')||get(a,'thumbnailOverlayBadgeViewModel','thumbnailBadges')||[];
b.forEach(function(b){
var a=get(b,'thumbnailBadgeViewModel');
m=m||text(get(a,'text'));
n=n||get(a,'badgeStyle')==='THUMBNAIL_OVERLAY_BADGE_STYLE_LIVE';
o=o|| /UPCOMING/.test(get(a,'badgeStyle')||'');
q=q||get(a,'icon','sources',0,'clientResource','imageName')==='AUDIO';
});
});
var b={id:l||a.contentId,title:text(get(f,'title')),channel:d[0]||'',length:duration(m),info:d[1]||''};
(get(f,'metadata','contentMetadataViewModel','metadataRows')||[]).forEach(function(a){
(a.badges||[]).forEach(function(a){
if(/MEMBERS/.test(get(a,'badgeViewModel','badgeStyle')||'')){
b.members=true;
}
});
});
if(o){
b.upcoming=true;
}
if(n){
b.live=true;
b.labelIcon='live';
}
if(q){
b.audio=true;
}
if(l){
b.length='Mix';
b.labelIcon='mix';
b.stack=p;
if(typeof e.playlistId==='string'&&e.playlistId){
b.mix=e.playlistId;
}
b.image=picture(get(g,'image'));
}
if(i){
b.menu=menuOf(i);
}
return b;
}
function duration(a){
return /^\d+([:.]\d\d)+$/.test(a)?a.replace(/\./g,':'):'';
}
function pageButton(j){
var a=j.toggleButtonRenderer;
if(a&&a.defaultServiceEndpoint&&a.toggledServiceEndpoint){
var d=text(a.defaultText);
return{text:d,icon:iconOf(a.defaultIcon),toggle:{on:!!a.isToggled,texts:[d,text(a.toggledText)||d],
icons:[iconOf(a.defaultIcon),iconOf(a.toggledIcon)||iconOf(a.defaultIcon)],commands:[a.defaultServiceEndpoint,a.toggledServiceEndpoint]}};
}
var b=j.buttonRenderer;
if(get(b,'navigationEndpoint','watchEndpoint')){
var e=iconOf(b.icon);
return{text:text(b.text),icon:e,play:{loop:e==='LOOP',shuffle:e==='SHUFFLE'}};
}
var f=get(b,'command','openPopupAction','popup','overlaySectionRenderer','overlay');
if(!f){
return null;
}
var k=get(f,'overlayTwoPanelRenderer','actionPanel','overlayPanelRenderer');
var g=k||f.overlayPanelRenderer;
var l=get(g,'header','overlayPanelHeaderRenderer');
var h=get(g,'content','overlayPanelItemListRenderer')||{};
var m=(h.items||[]).map(function(a){return a.buttonRenderer;}).filter(function(a){return!!a;});
var c={text:text(b.text),icon:iconOf(b.icon)};
if(k){
var i=[];
var n=m.some(function(a){return get(a,'secondaryIcon','iconType')==='CHECK';});
(h.items||[]).forEach(function(c,d){
var a=c.buttonRenderer;
var b=a&&commandsOf(a.command).filter(function(a){return!!a.browseEndpoint;})[0];
if(b){
var e=n?get(a,'secondaryIcon','iconType')==='CHECK':d===(h.selectedIndex||0);
i.push({text:text(a.text),chosen:e,page:pageOf(b)});
}
});
c.choices={title:text(l&&l.title),items:i};
return i.length?c:null;
}
c.ask=askOf(g,T)||undefined;
return c.ask?c:null;
}
function iconOf(a){
return get(a,'iconType')||'';
}
function commandsOf(a){
var b=get(a,'authDeterminedCommand','authenticatedCommand');
if(b){
return commandsOf(b);
}
var c=get(a,'commandExecutorCommand','commands');
return c?c.reduce(function(a,b){return a.concat(commandsOf(b));},[]):a?[a]:[];
}
function toastOf(b){
var c=text(get(first(b,'overlayToastRenderer'),'title'));
var a=c?null:first(b,'overlayMessageRenderer');
if(!a){
return c;
}
var d= /TOAST/.test(a.style)||all(b,'openPopupAction').some(function(b){
return b.popupType==='TOAST'&&get(b,'popup','overlayMessageRenderer')===a;
});
return d?text(a.title):'';
}
function askOf(c,e){
var b=get(c,'header','overlayPanelHeaderRenderer');
var a=all(c,'buttonRenderer');
if(!a.length){
a=all(get(c,'content'),'compactLinkRenderer');
}
var press=function(a){return a.command||a.serviceEndpoint;};
var d=a.length===2&&commandsOf(press(a[0])).filter(function(a){
return e.some(function(b){return!!a[b];});
})[0];
return b&&d?{title:text(b.title),subtitle:text(b.subtitle),picture:picture(b.image),
yes:text(a[0].text||a[0].title),no:text(a[1].text||a[1].title),command:d,
done:toastOf(press(a[0]))}:null;
}
function lineText(a){
return(get(a,'lineRenderer','items')||[]).map(function(a){
return text(get(a,'lineItemRenderer','text'));
}).filter(function(a){return a;}).join(' ');
}
function countOf(f){
var c=get(f,'lineRenderer','items')||[];
var a=false;
for(var b=0;b<c.length;b++){
var d=text(get(c[b],'lineItemRenderer','text'));
var e=a&& /^\d[\d.,\s]*/.exec(d);
if(e){
return+e[0].replace(/\D/g,'');
}
a=a||d==='\u2022';
}
return 0;
}
function membersOnly(a){
for(var b=0;a&&b<a.length;b++){
var d=get(a[b],'lineRenderer','items')||[];
for(var c=0;c<d.length;c++){
if(/MEMBERS/.test(get(d[c],'lineItemRenderer','badge','metadataBadgeRenderer','style')||'')){
return true;
}
}
}
return false;
}
function lineBadges(a){
return(get(a,'lineRenderer','items')||[]).map(function(a){
return text(get(a,'lineItemRenderer','badge','metadataBadgeRenderer','label'));
}).filter(function(a){return a;});
}
function text(a){
if(!a){
return'';
}
if(typeof a==='string'){
return a;
}
if(a.simpleText!==undefined){
return a.simpleText;
}
if(a.content!==undefined){
return a.content;
}
return(a.runs||[]).map(function(a){return a.text||'';}).join('');
}
function get(a){
for(var b=1;b<arguments.length&&a;b++){
a=a[arguments[b]];
}
return a;
}
function first(a,c){
if(a&&typeof a==='object'){
for(var b in a){
var d=b===c?a[b]:first(a[b],c);
if(d!==undefined){
return d;
}
}
}
return undefined;
}
function all(a,d,e){
var b=e||[];
if(a&&typeof a==='object'){
for(var c in a){
if(c===d){
b.push(a[c]);
}
else{
all(a[c],d,b);
}
}
}
return b;
}
new a(5*60*1000,8,true,true);
new Uint16Array(new Uint32Array([1]).buffer)[0]===1;
new a(5*60*1000,3,true,true);
new a(5*60*1000,3,false,true);
Promise.resolve();
function watchInfoOf(a){
var d=get(a,'contents','singleColumnWatchNextResults');
var b=first(get(d,'results'),'videoMetadataRenderer')||{};
var c=get(b,'owner','videoOwnerRenderer')||{};
var q=(a&&a.engagementPanels||[]).map(function(a){return a.engagementPanelSectionListRenderer||{};});
var panel=function(a){return q.filter(function(b){return b.panelIdentifier===a;})[0];};
var r=get(panel('video-description-ep-identifier'),'content','structuredDescriptionContentRenderer','items')||[];
var part=function(a){
return r.filter(function(b){return!!(b&&b[a]);}).map(function(b){return b[a];})[0];
};
var l=part('expandableVideoDescriptionBodyRenderer');
var m=get(d,'autoplay','autoplay','sets')||[];
var n=get(a,'transportControls','transportControlsRenderer','buttons');
var o=first(n,'likeButtonRenderer');
var s=text(get(o,'likeCountText'));
var t=first(n,'subscribeButtonRenderer')||first(c,'subscribeButtonRenderer');
var e=get(d,'playlist','playlist');
var f=get(d,'pivot','sectionListRenderer','contents')||[];
var u=get(f[0],'shelfRenderer','content','horizontalListRenderer','items',0,'tileRenderer','onSelectCommand','watchEndpoint','playlistId');
var g=[];
var playable=function(b){
var a=[];
rowsOf({sectionListRenderer:{contents:b}}).shelves.forEach(function(b){
if(b.shorts){
g=g.concat(b.videos);
}
else{
a=a.concat(b.videos.filter(function(a){return!a.page;}));
}
});
return a;
};
var j=e&&e.playlistId&&u===e.playlistId?{title:text(e.title),total:+e.totalVideos||0,videos:playable(f.slice(0,1))}:
undefined;
var h=j?playable(f.slice(1)):playable(f);
var k=get(m[0],'nextVideoRenderer','maybeHistoryEndpointRenderer','endpoint','watchEndpoint','videoId')||
get(m[0],'autoplayVideoRenderer','autonavEndpointRenderer','endpoint','watchEndpoint','videoId')||'';
h=h.filter(function(a){return a.id===k;}).concat(h.filter(function(a){return a.id!==k;}));
var i={
title:text(b.title),
channel:text(c.title),
channelPage:pageOf(c.navigationEndpoint),
channelHandle:handleOf(get(c,'navigationEndpoint','browseEndpoint','canonicalBaseUrl')),
avatar:picture(c.thumbnail),
subscribers:text(c.subscriberCountText),
views:text(get(b,'viewCount','videoViewCountRenderer','shortViewCount'))||text(get(b,'viewCount','videoViewCountRenderer','viewCount')),
age:text(b.dateText),
published:text(b.publishedTimeText),
likes:s,
related:h,
next:k,
comments:get(panel('comment-item-section'),'content','sectionListRenderer','contents',0,'itemSectionRenderer','continuations',0,'reloadContinuationData','continuation')||'',
commentCount:text(get(panel('comment-item-section'),'header','engagementPanelTitleHeaderRenderer','contextualInfo')),
like:likeOf$2(o),
subscribe:subscribeOf(t),
chapters:chaptersOf(a),
chat:get(d,'conversationBar','liveChatRenderer','continuations',0,'reloadContinuationData','continuation')||'',
description:text(get(l,'descriptionBodyText'))||text(get(l,'attributedDescriptionBodyText')),
notes:notesOf(part('expandableMetadataRenderer'),part('howThisWasMadeSectionViewModel'))
};
if(j){
i.queue=j;
}
var p=aiOf(a);
if(p){
i.ai=p;
}
if(g.length){
i.shorts=g;
}
return i;
}
var Y='how-this-was-made-section-item-section';
function aiOf(c){
var a=get(c,'playerOverlays','playerOverlayRenderer','playerDisclosure','paidContentOverlayRenderer');
var b=text(get(a,'text'));
var d=get(a,'navigationEndpoint','showEngagementPanelEndpoint','engagementPanelExtras','sectionListEngagementPanelExtras','scrollToItemSectionIdentifier');
return b&&d===Y?{text:b,ms:+a.durationMs||10000}:null;
}
function notesOf(d,a){
var b=[];
var g=get(d,'expandedContent','videoSummaryContentViewModel','paragraphs')||[];
var e=g.map(function(a){return text(get(a,'videoSummaryParagraphViewModel','text'));})
.filter(function(a){return!!a;}).join('\n\n');
var c=get(d,'header')||{};
if(e){
b.push({title:text(c.expandedTitle)||text(c.collapsedLabel),under:text(c.expandedSubtitle),text:e});
}
var f=text(get(a,'bodyText'));
if(f){
b.push({title:text(get(a,'sectionTitle')),under:text(get(a,'bodyHeader')),text:f});
}
return b;
}
function chaptersOf(b){
var a=(get(b,'frameworkUpdates','entityBatchUpdate','mutations')||[]).map(function(a){
return get(a,'payload','macroMarkersListEntity','markersList');
}).filter(function(a){return a&&a.markerType==='MARKER_TYPE_CHAPTERS';})[0];
return(a&&a.markers||[]).map(function(a){
return{title:text(a.title),start:+a.startMillis / 1000,picture:picture(a.thumbnailDetails)};
}).filter(function(a){return a.title&&a.start>=0;});
}
function likeOf$2(a){
if(!a||a.likesAllowed===false){
return null;
}
var b={};
(a.serviceEndpoints||[]).forEach(function(a){
if(a.likeEndpoint){
b[a.likeEndpoint.status]=a;
}
});
return{status:a.likeStatus||'INDIFFERENT',commands:b};
}
function subscribeOf(a){
var b=first(a,'subscribeEndpoint');
var c=first(a,'unsubscribeEndpoint');
if(!a||a.enabled===false||!b||!c){
return null;
}
var d=first(a,'subscriptionNotificationToggleButtonRenderer')||{};
var e=(d.states||[]).filter(function(a){return a.notificationState;});
return{
subscribed:!!a.subscribed,
on:{subscribeEndpoint:b},
off:{unsubscribeEndpoint:c},
bell:e.map(function(b){
var a=get(b,'inlineMenuButton','buttonRenderer');
return{name:text(get(a,'text')),command:get(a,'serviceEndpoint')};
}),
bellAt:e.map(function(a){return a.stateId;}).indexOf(d.currentStateId)
};
}
var Z=240;
var $=1280;
new a(60*60*1000,12,true,true);
function liveNowOf(a,b){
return liveNamed(rowsOf(a),JSON.parse(b))||null;
}
function madeChannel(b,c){
var a=channelOf(b,c);
a.rows.at=Date.now();
return a;
}
function channelOf(c,m){
var a=get(c,'contents','tvBrowseRenderer','content','tvSurfaceContentRenderer','header','channelHeaderRenderer')||
first(c,'channelHeaderRenderer')||{};
var h=get(a,'selectableDescription','selectableTextRenderer');
var i=first(h,'aboutChannelViewModel')||{};
var d=rowsOf(c);
var j=[];
d.shelves=d.shelves.filter(function(a){
a.videos=a.videos.filter(function(a){
var b=!!a.page&&a.page.browseId===m&&!!a.page.params;
if(b){
j.push(isShortsTab(a.page)?{title:a.title,page:a.page,shorts:true}:{title:a.title,page:a.page});
}
return!b;
});
return a.videos.length>0;
});
var b=(a.buttons||[]).map(function(a){return a.buttonRenderer;}).filter(function(a){
return a&&get(a,'navigationEndpoint','watchEndpoint','videoId');
})[0];
var e=a.title?{}:get(c,'contents','tvBrowseRenderer','content','tvSurfaceContentRenderer','header','tvSurfaceHeaderRenderer')||{};
var k=get(e,'avatar','avatarLockupRenderer')||{};
var f=text(a.title)||text(k.title).replace(/ - Topic$/,'')||d.title;
var g=get(b,'onFocusCommand','startInlinePlaybackCommand');
var l=get(g,'playbackEndpoint','watchEndpoint','videoId');
return{
title:f,
subtitle:lineText(a.subtitle),
avatar:picture(a.avatar||k.thumbnail,Z),
banner:banner(a.backgroundImage||e.banner),
description:shortDescription(get(h,'compactDescription')),
about:i.description||'',
facts:(i.infoRows||[]).map(function(a){return text(a.label);}).filter(function(a){return a;}),
mix:b?{id:get(b,'navigationEndpoint','watchEndpoint','videoId'),title:text(b.text)+': '+f,channel:f,length:'',info:'',
list:idsOf(get(b,'navigationEndpoint','watchEndpoint','params'))}:null,
mixPreview:l?{id:l,delay:+g.delayMs||0,sound:!g.muted}:null,
subscribe:subscribeOf(all(a.buttons||e.buttons,'subscribeButtonRenderer')[0]),
pages:j,
rows:d
};
}
function isShortsTab(a){
return paramBytes(a.params).indexOf('\x72\x00')>=0;
}
function shortDescription(b){
var a=b&&b.runs;
if(a&&a.length>1&& /^\s*\.\.\./.test(a[a.length-1].text||'')){
return text({runs:a.slice(0,-1)}).replace(/\s+$/,'');
}
return text(b).replace(/\s+\.\.\.\S+$/,'');
}
function idsOf(e){
var c=[];
var b=paramBytes(e);
for(var a=0;a+12<b.length;a++){
var d=b.substr(a+2,11);
if(b.charCodeAt(a)===0x2a&&b.charCodeAt(a+1)===11&& /^[\w-]{11}$/.test(d)){
c.push(d);
a+=12;
}
}
return c;
}
function banner(a){
return picture(a,undefined,$);
}
function shortOf(a,b,c){
return{short:true,id:a,title:b,channel:c,length:'',info:'',style:'short'};
}
new a(10*60*1000,6,false,true);
function reelOf(b,i){
var c=get(b,'overlay','reelPlayerOverlayRenderer')||{};
var d=get(c,'reelPlayerHeaderSupportedRenderers','reelPlayerHeaderRenderer')||{};
var j=get(b,'replacementEndpoint','reelWatchEndpoint')||{};
var e=i||j.videoId||'';
var k=(b&&b.engagementPanels||[]).map(function(a){return a.engagementPanelSectionListRenderer||{};});
var panel=function(a){return k.filter(function(b){return get(b,'identifier','tag')===a;})[0];};
var f=get(c,'badge','metadataBadgeRenderer');
var a={id:e,title:text(d.reelTitleText),age:text(d.timestampText),handle:text(d.channelTitleText),channel:'',
channelPage:pageOf(d.channelNavigationEndpoint)||pageOf(get(d,'channelTitleText','runs',0,'navigationEndpoint')),
avatar:picture(d.channelThumbnail,0,48),subscribe:subscribeOf(get(c,'subscribeButtonRenderer','subscribeButtonRenderer')),
like:null,comments:'',commentCount:'',commentsVia:'next',remix:null,notInterested:null,link:linkOf(c,e),
facts:[],description:'',loop:b&&b.loopBehavior!=='REEL_LOOP_BEHAVIOR_SINGLE_PLAY',
ai:get(f,'icon','iconType')==='INFO'?text(get(f,'label')):'',
next:b&&b.sequenceContinuation||''};
(get(c,'buttonBar','reelActionBarViewModel','buttonViewModels')||[]).forEach(function(d){
var c=get(d,'reelActionBarButtonViewModel','buttonViewModel')||{};
var b=c.buttonViewModel||{};
if(c.likeButtonViewModel){
a.like=likeOf$1(c.likeButtonViewModel);
}
else if(/^COMMENT/.test(b.iconName||'')){
a.commentCount=b.title||'';
}
else if(/^REMIX/.test(b.iconName||'')){
a.remix={title:b.title||'',lines:[]};
}
});
var g=get(panel('shorts-comments-panel'),'content','sectionListRenderer','contents',0,'itemSectionRenderer')||{};
a.comments=get(g,'continuations',0,'reloadContinuationData','continuation')||'';
a.commentsVia= /BROWSE/.test(g.continuationService||'')?'browse':'next';
a.commentCount=a.commentCount||text(get(panel('shorts-comments-panel'),'header','engagementPanelTitleHeaderRenderer','contextualInfo'));
if(a.remix){
var h=get(panel('engagement-panel-shorts-remix-handoff'),'content','sectionListRenderer','contents',0,'itemSectionRenderer','contents',0,'qrCodeRenderer','labels')||[];
a.remix.lines=[text(h[0]),text(h[1])];
}
(get(panel('video-description-ep-identifier'),'content','structuredDescriptionContentRenderer','items')||[]).forEach(function(d){
var b=d.videoDescriptionHeaderRenderer;
var c=d.expandableVideoDescriptionBodyRenderer;
if(b){
a.title=a.title||text(b.title);
a.channel=text(b.channel);
a.facts=(b.factoid||[]).map(function(a){
return{value:text(get(a,'factoidRenderer','value')),label:text(get(a,'factoidRenderer','label'))};
}).filter(function(a){return a.value;});
}
else if(c){
a.description=text(c.descriptionBodyText)||text(c.attributedDescriptionBodyText);
}
});
var l=get(c,'moreButton','reelMoreButtonRenderer','onClickCommand','openPopupAction','popup','overlaySectionRenderer','overlay','overlayTwoPanelRenderer','actionPanel','overlayPanelRenderer','content','overlayPanelItemListRenderer','items')||[];
l.forEach(function(c){
var b=c.compactLinkRenderer||{};
if(get(b,'icon','iconType')==='NOT_INTERESTED'&&b.serviceEndpoint){
a.notInterested={title:text(b.title),command:b.serviceEndpoint};
}
});
return a;
}
function likeOf$1(d){
var a=get(d,'toggleButtonViewModel','toggleButtonViewModel')||{};
var b=get(a,'defaultButtonViewModel','buttonViewModel')||{};
var e=get(a,'toggledButtonViewModel','buttonViewModel')||{};
if(a.isTogglingDisabled){
return null;
}
var c={status:get(d,'likeStatusEntity','likeStatus')||(a.isToggled?'LIKE':'INDIFFERENT'),commands:{},
counts:{INDIFFERENT:b.title||'',LIKE:e.title||b.title||''}};
[b,e].forEach(function(d){
var a=get(d,'onTap','innertubeCommand');
var b=get(a,'likeEndpoint','status');
if(b){
c.commands[b]=a;
}
});
return c.commands.LIKE?c:null;
}
function linkOf(b,c){
var a=null;
var walk=function(b,g){
if(a||!b||typeof b!=='object'){
return;
}
var f=text(b.title)||text(b.text)||text(b.displayText)||g;
var e=b.watchEndpoint;
if(e&&e.videoId&&e.videoId!==c&&f){
a={id:e.videoId,title:f};
return;
}
for(var d in b){
if(d!=='videoReporting'&&d!=='moreButton'&&d!=='subscribeButtonRenderer'&&d!=='accessibility'){
walk(b[d],f);
}
}
};
walk(b,'');
return a;
}
function sequenceOf(a){
var b=[];
(a&&a.entries||[]).forEach(function(c){
var a=get(c,'command','reelWatchEndpoint')||{};
if(!a.videoId||get(a,'adClientParams','isAd')||a.videoType==='REEL_VIDEO_TYPE_AD'){
return;
}
b.push(shortOf(a.videoId,'',''));
});
return{shorts:b,next:a&&a.continuation||''};
}
var u=20;
var h= /[\u1100-\u115F\u2E80-\u303E\u3041-\u33FF\u3400-\u4DBF\u4E00-\u9FFF\uA000-\uA4CF\uAC00-\uD7A3\uF900-\uFAFF\uFE30-\uFE4F\uFF00-\uFF60\uFFE0-\uFFE6]/;
var v=1000000;
var _=3000000;
var q=1000000;
var r=1500000;
var aa=3000000;
var w=300;
var x='.!?\u2026';
var i='\u3002\uff01\uff1f';
var ba='"\'\u201d\u2019\u00bb)]\u300d\u300f';
var y='"\'\u201c\u2018\u00ab([\u300c\u300e';
var z=',;:\u2014\u2013\u3001\uff0c\uff1b\uff1a';
var ca={
mr:true,mrs:true,ms:true,dr:true,prof:true,sr:true,jr:true,st:true,mt:true,vs:true,lt:true,col:true,
gen:true,sgt:true,capt:true,rev:true,hon:true
};
var A=10000000;
var j= /^(\S+)\s+-->\s+(\S+)(.*)?$/;
var B= /<((?:\d+:)?\d{1,2}:\d{2}[.,]\d{1,3})>/g;
var k='\uE000';
var da='&#57344;';
var ea= /(\S+?):(\S+)/g;
var C=512;
var fa=64;
var D=700000;
var ga=400000;
var ha=160000;
var ia=12000;
var ja=20;
var ka=60;
var E=10;
var la=3;
var F=3;
var ma=3;
var na=5;
var oa=300;
var G=200;
var pa= /[\u3002\uFF01\uFF1F]+|[.!?\u2026]+["'\u201D\u2019\u00BB)\]\u300D\u300F]*(?= +[^a-z ]|$)/g;
var f= /<(?:\d+:)?\d{1,2}:\d{2}[.,]\d{1,3}>/g;
function likeOf(l,a,e){
var f=Math.max(1,Math.floor((a.length-e) / oa));
var g=0;
var h=0;
for(var c=e;c<a.length;c+=f){
var b=c;
var i=Math.min(a.length,c+f);
while(b<i&&(!a[b]||a[b].indexOf('-->')>=0|| /^\d+$/.test(a[b]))){
b++;
}
if(b>=i){
continue;
}
var d=a[b];
var j=(d.length>G?d.substring(0,G):d).replace(/<[^>]*>/g,'');
var k=j.match(pa);
g+=j.length+1;
h+=k?k.length:0;
}
return{punctuated:h*w>=g,rolling:timedIn(l)};
}
function timedIn(b){
f.lastIndex=0;
while(f.exec(b)){
var c=pastTags(b,f.lastIndex);
var a=c;
var d=b.charAt(a);
if(d==='\r'){
a=pastTags(b,b.charAt(a+1)==='\n'?a+2:a+1);
}
else if(d==='\n'){
a=pastTags(b,a+1);
}
if(a<b.length&& /\S/.test(b.charAt(a))){
f.lastIndex=0;
return true;
}
f.lastIndex=c;
}
return false;
}
function pastTags(c,a){
var f=c.length;
for(;;){
var d=c.charAt(a);
if(d===' '||d==='\t'){
a++;
continue;
}
if(d==='<'){
var b=a+1;
var e='';
while(b<f&&(e=c.charAt(b))!=='>'&&e!=='\n'){
b++;
}
if(b<f&&e==='>'){
a=b+1;
continue;
}
}
return a;
}
}
function linesOf(a){
return(a||'').split(/\r\n|\r|\n/);
}
function afterHeader(a){
if(!a.length||!/^\uFEFF?WEBVTT(?:[ \t].*)?$/.test(a[0])){
return-1;
}
var b=1;
while(b<a.length&&a[b]!==''){
b++;
}
return b;
}
function cueLineAt(c,h,f,i){
var b=h;
var a=f;
while(b<a){
var d=(b+a)>>1;
var e=cueLine(c,d,a);
if(e>=a){
a=d;
continue;
}
var g=j.exec(c[e]);
var k=g?timestampUs(g[1]):NaN;
if(k>=i){
a=d;
}
else{
b=e+1;
}
}
return cueLine(c,b,f);
}
function cueLine(b,a,c){
while(a<c&&b[a].indexOf('-->')<0){
a++;
}
return a;
}
var qa=(function(){
function SentenceJob(a,b,c){
this.maxChars=b;
this.done=false;
this.none=false;
this.whole=null;
this.part=null;
this.partAt=0;
this.before=0;
this.after=0;
this.tries=0;
this.headUs=0;
this.tailUs=0;
this.from=0;
this.to=0;
this.wanted=NaN;
this.styles=false;
this.like=null;
this.lines=linesOf(a);
this.first=afterHeader(this.lines);
this.parts=a.length>ia;
if(this.first<0){
this.lines=[];
this.done=this.none=true;
return;
}
this.styles=stylesOf(this.lines,this.first);
this.whole=new H(this.lines,this.first,this.lines.length,b,null,this.styles);
if(this.parts){
this.like=likeOf(a,this.lines,this.first);
}
this.aim(c);
}
SentenceJob.prototype.aim=function(a){
if(this.parts){
this.wanted=a;
}
};
SentenceJob.prototype.step=function(c){
if(this.done){
return null;
}
var a=this.wanted;
this.wanted=NaN;
if(a===a&&this.parts&&!(a>=this.from&&a<this.to)&&
!(this.part&&Math.abs(a-this.partAt)<na)){
this.partAt=a;
this.before=ja;
this.after=ka;
this.tries=1;
this.startPart();
}
while(this.part){
if(!this.part.step(c)){
return null;
}
var d=this.partMade(this.part);
if(d){
return d;
}
}
if(!this.whole.step(c)){
return null;
}
var b=this.whole.result;
this.whole=null;
this.lines=[];
this.done=true;
this.none=!b;
return b?made(smoothed(b,0,b.starts.length,this.maxChars,true,true),true):null;
};
SentenceJob.prototype.startPart=function(){
var a=this.lines;
var c=this.partAt;
var b=cueLineAt(a,this.first,a.length,(c-this.before-E)*1e6);
var e=cueLineAt(a,b,a.length,(c+this.after)*1e6);
this.part=null;
if(e<=b){
return;
}
for(var g=la,d=b-1;g>0&&d>this.first;d--){
if(a[d].indexOf('-->')>=0){
b=d;
g--;
}
}
var h=j.exec(a[b]);
var f=h?timestampUs(h[1]):NaN;
this.headUs=b<=cueLine(a,this.first,a.length)?-Infinity:
Math.max((c-this.before)*1e6,f===f?f+E*1e6:0);
this.tailUs=e>=a.length?Infinity:(c+this.after)*1e6;
this.part=new H(a,b,e,this.maxChars,this.like,this.styles);
};
SentenceJob.prototype.partMade=function(i){
this.part=null;
var a=i.result;
if(!a){
return null;
}
var j=this.tailUs===Infinity;
var k=i.sure(this.headUs,this.tailUs);
var d=k[0];
var f=k[1];
var e=d>0||this.headUs!==-Infinity?(d<a.starts.length?a.starts[d] / 1e6:Infinity):-Infinity;
var b=f<a.starts.length?a.starts[f] / 1e6:j?Infinity:-Infinity;
var g=this.partAt;
var h=d<f;
var c=null;
if(h&&b!==-Infinity){
c=smoothed(a,d,f,this.maxChars,e===-Infinity,b===Infinity);
if(c){
e=c.from / 1e6;
b=c.to / 1e6;
}
else{
h=false;
}
}
if(c&&g>=e&&g<b){
this.from=e;
this.to=b;
return made(c,false);
}
var l=!(h&&g>=e)&&this.headUs!==-Infinity;
var m=!(h&&g<b)&&!j;
if(this.tries>=ma||!l&&!m){
this.parts=false;
return null;
}
this.tries++;
if(l){
this.before*=F;
}
if(m){
this.after*=F;
}
this.startPart();
return null;
};
return SentenceJob;
}());
function made(a,e){
if(!a){
return null;
}
var c=[];
var d=[];
for(var b=0;b<a.starts.length;b++){
c.push(a.starts[b] / 1e6);
d.push(a.ends[b] / 1e6);
}
return{whole:e,from:a.from / 1e6,to:a.to / 1e6,starts:c,ends:d,text:a.texts.join('\n')};
}
function shownEnd(a,b){
var c=a.heldTo?a.heldTo[b]:a.ends[b];
if(b+1<a.starts.length){
var d=a.starts[b+1]-c;
if(d>0&&d<ga){
return a.starts[b+1];
}
}
return c;
}
function shownChars(a){
var c=a.length;
if(h.test(a)){
for(var b=0;b<a.length;b++){
if(h.test(a.charAt(b))){
c++;
}
}
}
return c;
}
function closes(a,b){
var c=shownEnd(a,b);
return c-a.starts[b]>=D||b+1>=a.starts.length||a.starts[b+1]!==c;
}
function smoothed(b,m,d,n,o,p){
var q=b.starts.length;
var a=m;
var j=-Infinity;
if(!o){
while(a<d&&!closes(b,a)){
a++;
}
if(a>=d){
return null;
}
j=shownEnd(b,a);
a++;
}
if(a>=d){
return null;
}
var c={from:j,to:p?Infinity:b.starts[d],starts:[],ends:[],texts:[]};
while(a<d){
var h=b.starts[a];
var f=shownEnd(b,a);
var e=b.texts[a];
var g=-1;
while(f-h<D&&a+1<q&&b.starts[a+1]===f){
if(a+1>=d){
c.to=h;
return c.starts.length?c:null;
}
var k=b.texts[a+1];
if(g<0){
g=shownChars(e);
}
var l=shownChars(k);
if(g+1+l>n){
break;
}
e+=(i.indexOf(e.charAt(e.length-1))>=0?'':' ')+k;
g+=1+l;
a++;
f=shownEnd(b,a);
}
c.starts.push(h);
c.ends.push(f);
c.texts.push(e);
a++;
}
return c;
}
var H=(function(){
function Build(b,c,d,e,a,f){
this.lines=b;
this.at=c;
this.stop=d;
this.maxChars=e;
this.like=a;
this.styles=f;
this.result=null;
this.stage=1;
this.cues=[];
this.times=[];
this.byStart=[];
this.nextCue=0;
this.active=[];
this.shown=[];
this.rolling=false;
this.pieces=[];
this.previous='';
this.previousNew='';
this.builder=null;
this.ranges=[];
this.parts=[];
this.sentences=[];
this.firstParts=[];
this.startsUs=[];
this.endsUs=[];
this.heldTo=[];
this.texts=[];
this.rolling=!!a&&a.rolling;
}
Build.prototype.step=function(a){
var b=0;
while(this.stage<9){
if((++b&15)===0&&Date.now()>=a){
return false;
}
this.turn();
}
return true;
};
Build.prototype.turn=function(){
switch(this.stage){
case 1:
this.readCue();
break;
case 2:
this.events();
break;
case 3:
this.readShown();
break;
case 4:
this.toPieces();
break;
case 5:
this.startBuilding();
break;
case 6:
this.cutAtPauses();
break;
case 7:
this.join();
break;
default:
this.finish();
}
};
Build.prototype.readCue=function(){
var b=this.lines;
var d=this.stop;
var a=this.at;
if(a>=d){
this.lines=[];
this.stage=2;
return;
}
var h=b[a];
if(h==='STYLE'){
a++;
while(a<d&&b[a]!==''){
a++;
}
this.at=a;
return;
}
if(h.indexOf('NOTE')===0){
while(a<d&&b[a++]!==''){
}
this.at=a;
return;
}
var c=j.exec(b[a++]);
if(!c){
if(a>=d){
this.at=a;
return;
}
c=j.exec(b[a++]);
if(!c){
this.at=a;
return;
}
}
var f=timestampUs(c[1]);
var g=timestampUs(c[2]);
if(!(f===f&&g===g)){
this.at=a;
return;
}
var e='';
while(a<d&&b[a]!==''){
if(e.length){
e+='\n';
}
e+=trim(b[a++]);
}
this.at=a+1;
this.cues.push(cueOf(f,g,c[3]||'',e,this.styles));
};
Build.prototype.events=function(){
var b=this.cues;
var c=[];
var d=[];
var h=true;
var i=true;
for(var a=0;a<b.length;a++){
h=h&&(!a||b[a].start>=b[a-1].start);
i=i&&(!a||b[a].end>=b[a-1].end);
c.push(b[a].start);
d.push(b[a].end);
}
var numeric=function(a,b){return a-b;};
if(!h){
c.sort(numeric);
}
if(!i){
d.sort(numeric);
}
var e=[];
var f=0;
var g=0;
while(f<c.length||g<d.length){
var j=g>=d.length||f<c.length&&c[f]<=d[g]?c[f++]:d[g++];
if(!e.length||j>e[e.length-1]){
e.push(j);
}
}
this.times=e;
this.byStart=byStart(b);
this.at=0;
this.stage=3;
};
Build.prototype.readShown=function(){
var c=this.times;
var a=this.at;
if(a>=c.length){
this.cues=[];
this.byStart=[];
this.active=[];
this.at=0;
this.stage=4;
return;
}
var b=c[a];
var i=a+1<c.length?c[a+1]:b+aa;
var d=this.cues;
var e=[];
for(var f=0;f<this.active.length;f++){
if(d[this.active[f]].end>b){
e.push(this.active[f]);
}
}
while(this.nextCue<this.byStart.length&&d[this.byStart[this.nextCue]].start<=b){
var g=this.byStart[this.nextCue++];
if(d[g].end>b){
insertSorted(e,g);
}
}
this.active=e;
var h=read(cuesAt(d,e),b,i);
if(h.wordStarts.length){
this.rolling=true;
}
this.shown.push(h);
this.at=a+1;
};
Build.prototype.toPieces=function(){
var d=this.shown;
var b=this.at;
if(b>=d.length){
this.shown=[];
this.stage=this.pieces.length?5:9;
return;
}
this.at=b+1;
var a=d[b];
if(!a.text){
if(!this.rolling){
this.previous='';
this.previousNew='';
}
return;
}
var e=newTextStart(a.text,this.previous,this.previousNew);
this.previous=a.text;
if(e>=a.text.length){
var c=this.pieces;
if(c.length){
var f=c[c.length-1];
f.end=Math.max(f.end,a.end);
}
return;
}
var g=toPiece(a,e);
this.previousNew=g.text;
this.pieces.push(g);
};
Build.prototype.startBuilding=function(){
if(!this.builder){
this.builder=new ra(this.pieces,this.maxChars);
return;
}
var a=this.builder;
if(!a.splitAtEnds(this.ranges,C)){
return;
}
a.punctuated=this.like?this.like.punctuated:a.ends*w>=a.text.length;
this.at=0;
this.stage=6;
};
Build.prototype.cutAtPauses=function(){
var a=this.at;
if(a>=this.ranges.length){
this.at=0;
this.stage=7;
return;
}
var b=this.builder;
if(b.cutAtPauses(this.ranges[a][0],this.ranges[a][1],b.punctuated?_:v,this.parts,C)){
this.at=a+1;
}
};
Build.prototype.join=function(){
var a=this.at;
if(a>=this.parts.length){
this.at=0;
this.stage=8;
return;
}
var c=this.parts[a];
var e=this.builder.startUsAt(c[0]);
var b=this.sentences;
var d=this.startsUs;
if(b.length&&e<=d[d.length-1]){
b[b.length-1][1]=c[1];
}
else{
b.push(c);
this.firstParts.push(a);
d.push(e);
}
this.at=a+1;
};
Build.prototype.sure=function(k,l){
var d=this.startsUs.length;
var c=this.builder?this.builder.stretches:[];
var n=this.parts.length;
var h=this.firstParts;
var i=0;
if(k!==-Infinity){
var e=1;
i=d;
for(var a=0;a<d;a++){
while(e<c.length&&c[e]<h[a]){
e++;
}
if(e<c.length&&c[e]===h[a]&&c[e]>c[0]&&
this.startsUs[a]>=k){
i=a;
break;
}
}
}
var b=d;
if(l!==Infinity){
var f=c.length-1;
while(f>0&&c[f]>=n){
f--;
}
var m=f>=0?c[f]:0;
b=0;
while(b<d&&h[b]<m){
b++;
}
if(b>=d||h[b]>m){
b--;
}
var j=this.pieces;
var g=0;
while(g<j.length&&j[g].end<=l){
g++;
}
if(g<j.length){
var o=this.builder.offsets[g];
var a=0;
while(a<d&&this.sentences[a][1]<=o){
a++;
}
b=Math.min(b,a-1);
}
}
return[i,Math.max(i,b)];
};
Build.prototype.finish=function(){
var f=this.builder;
var g=this.sentences;
var b=this.startsUs;
var c=g.length;
var h=Math.min(c,this.at+fa);
for(var a=this.at;a<h;a++){
var d=g[a];
var i=f.saidUsAt(d[1]-1)+r;
if(a+1<c){
i=Math.min(i,b[a+1]);
}
var e=Math.max(i,b[a]+1);
this.endsUs.push(e);
this.texts.push(f.text.substring(d[0],d[1]));
this.heldTo.push(e-b[a]>q+r?
Math.min(e,f.saidByUs(d[0],d[1]-1,b[a],a+1<c?g[a+1][0]:-1)+r):e);
}
this.at=h;
if(h<c){
return;
}
this.result=c?{starts:b,ends:this.endsUs,texts:this.texts,heldTo:this.heldTo}:null;
this.stage=9;
};
return Build;
}());
function cueOf(c,d,f,a,g){
var b=cueText(a);
var e=placeOf(f);
return{
start:c,
end:d-c<=A?d:c+A,
text:b.text,
wordStarts:b.wordStarts,
wordTimes:b.wordTimes,
normal:e.normal,
drawn:e.drawn+'\u0001'+b.text+(a.search(B)<0&&
(sa.test(a)||g&&ta.test(a))?'\u0001'+a:'')
};
}
var sa= /<[biu]>/;
var ta= /<[A-Za-z][^>\s.]*\.[^>]+>/;
var I= /::cue\s*(?:\([^)]*\))?\s*\{/;
function stylesOf(b,c){
for(var a=1;a<c;a++){
if(b[a]==='Style:'){
return I.test(b.slice(a+1,c).join('\n'));
}
}
for(a=c;a<b.length&&b[a].indexOf('-->')<0;a++){
if(b[a]==='STYLE'){
var d=a+1;
while(a<b.length&&b[a]!==''){
a++;
}
if(I.test(b.slice(d,a).join('\n'))){
return true;
}
}
}
return false;
}
var ua= /^[+-]?(?:\d+\.?\d*|\.\d+)(?:[eE][+-]?\d+)?[fFdD]?$/;
var va= /^[+-]?\d+$/;
var J='\n';
var s={normal:true,drawn:''};
function placeOf(d){
if(d===J){
return s;
}
var e='';
var b=NaN;
var f='';
var g='';
var a=NaN;
var c='';
var h=NaN;
d.replace(ea,function(l,k,d){
var j=d.indexOf(',');
var i;
if(k==='line'){
g=j<0?'':anchorOf(d.substring(j+1));
d=j<0?d:d.substring(0,j);
if(d.charAt(d.length-1)==='%'){
i=percentage(d);
if(i===i){
b=i;
f='share';
}
}
else if(va.test(d)){
i=parseInt(d,10);
b=i<0?i-1:i;
f='row';
}
}
else if(k==='align'){
e=d==='start'||d==='left'?'start':d==='center'||d==='middle'?'middle':
d==='end'||d==='right'?'end':'';
}
else if(k==='position'){
c=j<0?'':anchorOf(d.substring(j+1));
i=percentage(j<0?d:d.substring(0,j));
if(i===i){
a=i;
}
}
else if(k==='size'){
i=percentage(d);
if(i===i){
h=i;
}
}
return l;
});
if(a===a&&!c){
c=e;
}
J=d;
s={normal:b!==b&&a!==a,drawn:[e,b,f,g,a,c,h].join(' ')};
return s;
}
function anchorOf(a){
return a==='start'?'start':a==='center'||a==='middle'?'middle':a==='end'?'end':'';
}
function percentage(a){
var b=a.substring(0,a.length-1);
return a.charAt(a.length-1)==='%'&&ua.test(b)?parseFloat(b) / 100:NaN;
}
function cueText(f){
var j=[];
var p=(f.indexOf(k)>=0?f.split(k).join(da):f).replace(B,function(b,a){
j.push(timestampUs(a));
return k;
});
var g=[];
var h=fromHtml(p,g);
var c=[];
var l=[];
var a='';
var d=0;
for(var e=0;e<g.length;e++){
var m=g[e];
a+=h.slice(d,m);
d=m+1;
if(h.charAt(d)===' '&&a.charAt(a.length-1)===' '){
d++;
}
var i=j[e];
if(i===i){
c.push(a.length);
l.push(i);
}
}
a+=h.slice(d);
var n=[];
var o=[];
for(var b=0;b<c.length;b++){
var q=b+1<c.length?c[b+1]:a.length;
if(q>c[b]){
n.push(c[b]);
o.push(l[b]);
}
}
return{text:a,wordStarts:n,wordTimes:o};
}
function fromHtml(e,n){
var c='';
var b='\n';
var f=-2;
var o=e.length;
var a=0;
while(a<o){
var d=e.charAt(a);
if(d==='<'&& /[A-Za-z\/!?]/.test(e.charAt(a+1))){
if(f!==-1&&f<=a){
f=e.indexOf('>',a+1);
}
if(f>=0){
var m= /^\/?\s*([A-Za-z][A-Za-z0-9]*)/.exec(e.slice(a+1,f));
var h=m?m[1].toLowerCase():'';
if(h==='br'||(h==='p'||h==='div')&&c&&b!=='\n'){
c+='\n';
b='\n';
}
a=f+1;
continue;
}
}
if(d==='&'){
var i= /^&(#[xX][0-9a-fA-F]+|#[0-9]+|[a-zA-Z][a-zA-Z0-9]*);/.exec(e.slice(a,a+12));
var j=i?decodeEntity(i[1]):null;
if(j!==null){
for(var l=0;l<j.length;l++){
var g=j.charAt(l);
if(g!==' '&&g!=='\n'){
c+=g;
b=g;
}
else if(b!==' '&&b!=='\n'){
c+=' ';
b=' ';
}
}
a+=i[0].length;
continue;
}
}
if(d===k){
n.push(c.length);
}
if(d!==' '&&d!=='\n'){
c+=d;
b=d;
}
else if(b!==' '&&b!=='\n'){
c+=' ';
b=' ';
}
a++;
}
return c;
}
var K={
amp:'&',lt:'<',gt:'>',quot:'"',apos:"'",nbsp:'\u00A0',lrm:'\u200E',rlm:'\u200F',hellip:'\u2026',
mdash:'\u2014',ndash:'\u2013',lsquo:'\u2018',rsquo:'\u2019',ldquo:'\u201c',rdquo:'\u201d',laquo:'\u00ab',
raquo:'\u00bb',copy:'\u00a9',reg:'\u00ae',trade:'\u2122',shy:'\u00AD',zwj:'\u200D',zwnj:'\u200C'
};
function decodeEntity(b){
if(b.charAt(0)==='#'){
var c=b.charAt(1)==='x'||b.charAt(1)==='X';
var a=parseInt(b.substr(c?2:1),c?16:10);
if(!(a>0&&a<=0x10ffff)){
return null;
}
if(a<0x10000){
return String.fromCharCode(a);
}
a-=0x10000;
return String.fromCharCode(0xd800+(a>>10),0xdc00+(a&0x3ff));
}
return Object.prototype.hasOwnProperty.call(K,b)?K[b]:null;
}
function timestampUs(e){
var a= /^(\d+(?::\d+)*)(?:[.,](\d+))?$/.exec(e);
if(!a){
return NaN;
}
var d=a[1].split(':');
var b=0;
for(var c=0;c<d.length;c++){
b=b*60+parseInt(d[c],10);
}
var f=a[2]?parseInt((a[2]+'00').substr(0,3),10):0;
return(b*1000+f)*1000;
}
function byStart(b){
var c=[];
var d=true;
for(var a=0;a<b.length;a++){
c.push(a);
d=d&&(a===0||b[a].start>=b[a-1].start);
}
if(!d){
c.sort(function(a,c){return b[a].start-b[c].start||a-c;});
}
return c;
}
function insertSorted(b,c){
var a=b.length;
while(a>0&&b[a-1]>c){
a--;
}
b.splice(a,0,c);
}
function cuesAt(i,f){
var d=[];
var g={};
var a=null;
var h=false;
for(var e=0;e<f.length;e++){
var b=i[f[e]];
if(g[b.drawn]){
continue;
}
g[b.drawn]=true;
if(!b.normal){
d.push(b);
}
else if(!a){
a=b;
}
else{
if(!h){
a={start:a.start,end:a.end,text:a.text,wordStarts:a.wordStarts.slice(),
wordTimes:a.wordTimes.slice(),normal:true,drawn:''};
h=true;
}
var j=a.text.length+1;
a.text+='\n'+b.text;
for(var c=0;c<b.wordStarts.length;c++){
a.wordStarts.push(j+b.wordStarts[c]);
a.wordTimes.push(b.wordTimes[c]);
}
}
}
if(a){
d.push(a);
}
return d;
}
function isSpace(a){
return a===32||a>=9&&a<=13||a>=0x1c&&a<=0x1f||a===0xa0||a===0x1680||a>=0x2000&&a<=0x200a||
a===0x2028||a===0x2029||a===0x202f||a===0x205f||a===0x3000;
}
function read(f,u,v){
var a='';
var b=[];
var r=[];
for(var d=0;d<f.length;d++){
var s=f[d].text;
if(!s){
continue;
}
if(a){
a+=' ';
}
var w=a.length;
a+=s;
for(var j=0;j<f[d].wordStarts.length;j++){
b.push(w+f[d].wordStarts[j]);
r.push(f[d].wordTimes[j]);
}
}
var o=[];
var g=0;
var k=true;
var c=[];
for(var l=0;l<a.length;l++){
c.push(g);
var x=a.charCodeAt(l);
if(isSpace(x)){
if(!k){
o.push(' ');
g++;
k=true;
}
}
else{
o.push(a.charAt(l));
g++;
k=false;
}
}
c.push(g);
var m=o.join('');
if(k&&g){
m=m.slice(0,-1);
}
var h=[];
var p=true;
for(var e=0;e<b.length;e++){
h.push(e);
p=p&&(e===0||c[b[e]]>=c[b[e-1]]);
}
if(!p){
h.sort(function(a,d){return c[b[a]]-c[b[d]]||a-d;});
}
var i=[];
var t=[];
for(var n=0;n<h.length;n++){
var q=c[b[h[n]]];
if(q<m.length&&(!i.length||q>i[i.length-1])){
i.push(q);
t.push(r[h[n]]);
}
}
return{text:m,wordStarts:i,wordTimes:t,start:u,end:v};
}
function newTextStart(a,b,c){
if(startsWithWords(a,b)){
return Math.min(a.length,b.length+1);
}
if(startsWithWords(a,c)){
return Math.min(a.length,c.length+1);
}
if(endsWithWords(b,a)){
return a.length;
}
return 0;
}
function startsWithWords(b,a){
return!!a&&b.length>=a.length&&b.substr(0,a.length)===a&&
(b.length===a.length||b.charAt(a.length)===' ');
}
function endsWithWords(a,b){
return!!b&&a.length>=b.length&&a.substr(a.length-b.length)===b&&
(a.length===b.length||a.charAt(a.length-b.length-1)===' ');
}
function toPiece(a,d){
var b=[];
var e=[];
for(var c=0;c<a.wordStarts.length;c++){
if(a.wordStarts[c]>=d-1){
var f=Math.max(0,a.wordStarts[c]-d);
if(!b.length||f>b[b.length-1]){
b.push(f);
e.push(a.wordTimes[c]);
}
}
}
return{text:a.text.substring(d),wordStarts:b,wordTimes:e,start:a.start,end:a.end};
}
function timeAt(a,c){
var b=Math.max(1,a.text.length);
return a.start+Math.floor((a.end-a.start)*Math.max(0,Math.min(c,b)) / b);
}
function floorIndex(d,f){
var b=0;
var c=d.length-1;
var e=-1;
while(b<=c){
var a=(b+c)>>1;
if(d[a]<=f){
e=a;
b=a+1;
}
else{
c=a-1;
}
}
return e;
}
function isLowerCase(a){
return a!==a.toUpperCase()&&a===a.toLowerCase();
}
function isLetter(a){
return a.toLowerCase()!==a.toUpperCase()||
/[\u00aa\u00ba\u01bb\u01c0-\u01c3\u0294\u05d0-\u05ea\u0620-\u064a\u066e-\u06d3\u0904-\u0939\u0e01-\u0e30\u3041-\u3096\u30a1-\u30fa\u3400-\u4dbf\u4e00-\u9fff\uac00-\ud7a3]/.test(a);
}
function trim(a){
var b=0;
var c=a.length;
while(b<c&&a.charCodeAt(b)<=32){
b++;
}
while(c>b&&a.charCodeAt(c-1)<=32){
c--;
}
return b>0||c<a.length?a.substring(b,c):a;
}
var ra=(function(){
function Builder(b,i){
this.pieces=b;
this.maxChars=i;
this.punctuated=false;
this.ends=0;
this.stretches=[];
this.offsets=[];
this.wide=null;
this.endsAt=0;
this.endsStart=0;
this.pausesAt=-1;
this.partStart=0;
var g=[];
var d=0;
for(var a=0;a<b.length;a++){
if(a){
d++;
}
this.offsets.push(d);
g.push(b[a].text);
d+=b[a].text.length;
}
var e=this.text=g.join(' ');
if(h.test(e)){
var f=[0];
for(var c=0;c<e.length;c++){
f.push(f[c]+(h.test(e.charAt(c))?1:0));
}
this.wide=f;
}
}
Builder.prototype.widthOf=function(a,b){
return b-a+(this.wide?this.wide[b]-this.wide[a]:0);
};
Builder.prototype.splitAtEnds=function(k,m){
var e=this.text;
var d=e.length;
var f=this.endsStart;
var l=this.ends;
var n=Math.min(d,this.endsAt+m);
for(var b=this.endsAt;b<n;b++){
var g=e.charAt(b);
var h=i.indexOf(g)>=0;
if(!h&&x.indexOf(g)<0){
continue;
}
var o=b;
var j=g==='.'||g==='\u2026';
var a=b+1;
while(a<d){
var c=e.charAt(a);
if(x.indexOf(c)>=0||i.indexOf(c)>=0){
h=h||i.indexOf(c)>=0;
j=j&&(c==='.'||c==='\u2026');
}
else if(ba.indexOf(c)<0){
break;
}
a++;
}
b=a-1;
if(!h&&a<d&&e.charAt(a)!==' '){
continue;
}
if(j&&(this.isAbbreviation(o)||this.isLowerCaseNext(a))){
continue;
}
this.addTrimmed(f,a,k);
f=a;
l++;
}
this.endsAt=b;
this.endsStart=f;
this.ends=l;
if(b<d){
return false;
}
this.addTrimmed(f,d,k);
return true;
};
Builder.prototype.isAbbreviation=function(b){
var d=this.text;
var c=(b>=1?d.lastIndexOf(' ',b-1):-1)+1;
while(c<b&&y.indexOf(d.charAt(c))>=0){
c++;
}
var a=d.substring(c,b);
if(!a){
return false;
}
if(a.length===1&&isLetter(a)||a.indexOf('.')>=0){
return true;
}
return ca.hasOwnProperty(a.toLowerCase());
};
Builder.prototype.isLowerCaseNext=function(a){
var b=this.text;
while(a<b.length&&(b.charAt(a)===' '||y.indexOf(b.charAt(a))>=0)){
a++;
}
return a<b.length&&isLowerCase(b.charAt(a));
};
Builder.prototype.addTrimmed=function(a,b,d){
var c=this.text;
while(a<b&&c.charAt(a)===' '){
a++;
}
while(b>a&&c.charAt(b-1)===' '){
b--;
}
if(b>a){
d.push([a,b]);
}
};
Builder.prototype.cutAtPauses=function(e,d,f,b,g){
var h=this.text;
if(this.pausesAt<0){
this.pausesAt=e+1;
this.partStart=e;
}
var c=this.partStart;
var i=Math.min(d-1,this.pausesAt+g);
for(var a=this.pausesAt;a<i;a++){
if(h.charAt(a)===' '&&this.pauseUsAt(a)>=f){
this.stretches.push(b.length);
this.cutLong(c,a,b);
c=a+1;
}
}
if(a<d-1){
this.pausesAt=a;
this.partStart=c;
return false;
}
this.stretches.push(b.length);
this.cutLong(c,d,b);
this.pausesAt=-1;
return true;
};
Builder.prototype.cutLong=function(b,c,e){
if(this.widthOf(b,c)<=this.maxChars){
this.addTrimmed(b,c,e);
return;
}
var h=this.text;
var f=Math.floor((b+c) / 2);
var i=-1;
var k=v-1;
var d=-1;
var g=-1;
for(var a=b+u;a<c-u;a++){
if(h.charAt(a)!==' '){
continue;
}
var l=this.pauseUsAt(a);
if(l>k){
k=l;
i=a;
}
var m=h.charAt(a-1);
var n=h.charAt(a+1);
if((z.indexOf(m)>=0||z.indexOf(n)>=0)&&
(d===-1||Math.abs(a-f)<Math.abs(d-f))){
d=a;
}
if(g===-1||Math.abs(a-f)<Math.abs(g-f)){
g=a;
}
}
var j=i!==-1?i:d!==-1?d:g;
if(j===-1){
this.addTrimmed(b,c,e);
return;
}
this.cutLong(b,j,e);
this.cutLong(j+1,c,e);
};
Builder.prototype.pauseUsAt=function(a){
var b=this.pieceAt(a-1);
if(b===this.pieceAt(a+1)&&!this.pieces[b].wordStarts.length){
return 0;
}
return this.startUsAt(a+1)-this.startUsAt(a-1);
};
Builder.prototype.pieceAt=function(b){
var a=Math.max(0,floorIndex(this.offsets,b));
if(a+1<this.pieces.length&&b>=this.offsets[a]+this.pieces[a].text.length){
a++;
}
return a;
};
Builder.prototype.startUsAt=function(b){
var c=this.pieceAt(b);
var a=this.pieces[c];
var d=Math.max(0,b-this.offsets[c]);
if(a.wordStarts.length){
var e=floorIndex(a.wordStarts,d);
return e>=0?a.wordTimes[e]:a.start;
}
return timeAt(a,d);
};
Builder.prototype.saidUsAt=function(c){
var d=this.pieceAt(c);
var a=this.pieces[d];
var e=Math.max(0,c-this.offsets[d]);
if(a.wordStarts.length){
var b=floorIndex(a.wordStarts,e);
var f=b>=0?a.wordTimes[b]:a.start;
var g=b+1<a.wordStarts.length?a.wordTimes[b+1]:a.end;
return Math.max(f,Math.min(g,f+q));
}
return timeAt(a,e+1);
};
Builder.prototype.saidByUs=function(e,b,f,c){
var a=this.pieceAt(b);
var d=this.pieces[a];
if(d.wordStarts.length||c>=0&&this.pieceAt(c)===a){
return Infinity;
}
var g=shownChars(this.text.substring(Math.max(e,this.offsets[a]),b+1))*ha;
return Math.max(f,d.start)+Math.max(q,g);
};
return Builder;
}());
var wa={
rows:rowsOf,
more:moreOf,
subscriptions:subscriptionsOf,
channel:madeChannel,
liveNow:liveNowOf,
watch:watchInfoOf,
reel:reelOf,
reelSequence:sequenceOf
};
var xa=40;
var ya=3000;
var d={};
var scope=self;
function work(b){
var a=d[b];
if(!a){
return;
}
var f=Date.now();
try{
var c=a.job.step(f+xa);
var e=Date.now();
a.worked+=e-f;
if(c&&a.first<0){
a.first=a.worked;
}
if(a.job.done){
delete d[b];
scope.postMessage({id:b,made:c,done:true,took:[a.first,a.worked,e-a.since]});
return;
}
if(c||e-a.posted>ya){
a.posted=e;
scope.postMessage({id:b,made:c,done:false});
}
}
catch(a){
delete d[b];
scope.postMessage({id:b,error:String(a&&a.message||a)});
return;
}
setTimeout(function(){work(b);},0);
}
function job(a){
if(a.kind==='sentences'){
var b=Date.now();
try{
d[a.id]={job:new qa(a.text,a.chars,a.at),since:b,posted:b,worked:Date.now()-b,first:-1};
}
catch(b){
scope.postMessage({id:a.id,error:String(b&&b.message||b)});
return;
}
work(a.id);
}
else if(a.stop){
delete d[a.id];
}
else if(d[a.id]){
d[a.id].job.aim(a.aim);
}
}
scope.onmessage=function(c){
var a=c.data;
if(a.kind==='sentences'||a.stop||a.aim!==undefined){
job(a);
return;
}
try{
setWindowWidth(a.width||1920);
var d=Date.now();
var e=JSON.parse(a.text);
var b=Date.now();
var f=dataJson(wa[a.kind](e,a.arg));
scope.postMessage({id:a.id,json:f,took:[b-d,Date.now()-b]});
}
catch(b){
scope.postMessage({id:a.id,error:String(b&&b.message||b)});
}
};
})();
