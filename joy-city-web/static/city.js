const cities={
 长春:['南湖公园','桂林路','净月潭','晴 −9°C','优 32'],
 杭州:['西湖','湖滨路','雷峰塔','多云 12°C','良 61'],
 深圳:['人才公园','东门老街','世界之窗','晴 22°C','优 29'],
 哈尔滨:['太阳岛','中央大街','冰雪大世界','小雪 −15°C','优 41']
}
let city=localStorage.cityName||'长春',index=0,timer,paused=false,day=0
const saved=()=>JSON.parse(localStorage.promos||'[]')
function items(){let [park,street]=cities[city];return [
 ['悦享星期五','每周五晚 8 点开抢，最高立减 100 元','每周五 20:00 进入限时抢券，选择门店优惠券。每个账号每批限领一次，领取后可在个人中心查看。'],
 ['城市快讯',street+'片区供水检修提醒',street+'周边示例街区计划在 22:00 至次日 06:00 检修。此为界面演示，请以供水部门正式公告为准。'],
 ['周末去哪儿',park+' · 城市漫游指南','从'+park+'开始散步，沿途拍照，到'+street+'享用晚餐。欢迎在悦享圈分享你的周末路线。'],
 ...saved().filter(x=>x[0]===city).map(x=>x.slice(1))]}
function art(){
 const repeat=(n,f)=>Array.from({length:n},(_,i)=>f(i)).join('')
 const windows=(x,y,n)=>repeat(n,i=>'<rect x="'+(x+i*16)+'" y="'+y+'" width="10" height="30" rx="4" fill="var(--glass)"/>')
 let landmark=`<rect x="10" y="152" width="410" height="70" fill="var(--wall)"/>
 <path fill="var(--roof)" d="M0 155L22 131H400L430 155Z"/>${windows(16,165,25)}
 ${[65,320].map(x=>`<g transform="translate(${x},0)"><rect y="111" width="45" height="110" fill="#ffe5bc"/><path d="M-6 114L22 75L51 114Z" fill="var(--roof)"/>${windows(9,126,2)}${windows(9,166,2)}</g>`).join('')}
 <path d="M128 222V99Q215 18 302 99V222Z" fill="#ffe6be" stroke="var(--wall)" stroke-width="9"/>
 <path d="M145 210V134A70 68 0 0 1 285 134V210Z" fill="var(--glass)"/>
 ${repeat(7,i=>`<path d="M215 140L${215+69*Math.cos(i*Math.PI/6)} ${140-66*Math.sin(i*Math.PI/6)}" stroke="#ffdda0" stroke-width="3"/>`)}
 <path d="M130 141H300V169H130Z" fill="var(--wall)"/><text x="215" y="162" font-size="21" text-anchor="middle" font-weight="bold" fill="white">长 春 站</text>
 ${repeat(6,i=>`<rect x="${146+i*26}" y="170" width="6" height="45" fill="#ffdfae"/>`)}<path d="M0 215H430V228H0Z" fill="var(--roof)"/>`
 if(city==='杭州')landmark=repeat(5,i=>`<g transform="translate(210,${188-i*35}) scale(${1-i*.09},1)"><rect x="-63" width="126" height="37" fill="var(--wall)"/>${windows(-52,4,7)}<path d="M-105 0Q-60 0 0 -28Q60 0 105 0L84 11H-84Z" fill="var(--roof)"/></g>`)
 if(city==='深圳')landmark=repeat(9,i=>`<path fill="var(--roof)" d="M${20+i*45} 225l15 -${i===4?222:80+i%3*36}l22 ${i===4?222:80+i%3*36}Z"/>`)
 if(city==='哈尔滨')landmark=[96,215,334].map((x,i)=>`<g transform="translate(${x},${i===1?0:54})"><rect x="-62" y="110" width="124" height="115" fill="var(--wall)"/><path d="M-60 110Q-84 70 0 10Q84 70 60 110Z" fill="var(--roof)"/>${windows(-53,124,7)}${windows(-53,172,7)}</g>`).join('')
 return `<svg viewBox="0 0 430 260"><circle cx="267" cy="132" r="119" fill="var(--sun)"/><path d="M0 212Q100 102 260 161T430 120V260H0Z" fill="var(--wall)" opacity=".35"/>${landmark}<path d="M0 205Q62 194 155 240Q355 240 430 176V260H0Z" fill="var(--roof)"/><path d="M0 238Q210 206 430 240V260H0Z" fill="var(--glass)"/></svg>`
}
function link(i){return '#story/'+city+'/'+i}
function slide(i,dir=1){
 let list=items();index=(i+list.length)%list.length
 let [title,sub]=list[index]
 $('frame').innerHTML=art()+'<section><small><select aria-label="切换城市" onchange="switchCity(this.value)">'+$('city').innerHTML+'</select></small><h1>'+esc(title)+'</h1><p>'+esc(sub)+'</p><a class="cta" href="'+link(index)+'">了解详情　→</a></section>'
 $('frame').querySelector('select').value=city
 $('frame').animate([{transform:'translateX('+dir*100+'%)'},{transform:'translateX(0)'}],{duration:380})
 $('dots').innerHTML=list.map((x,j)=>'<button aria-label="第'+(j+1)+'页" class="'+(j===index?'chosen':'')+'" onclick="slide('+j+')"></button>').join('')+'<button id="pause" aria-label="播放或暂停" onclick="paused=!paused;slide(index,0)">'+(paused?'▶':'Ⅱ')+'</button>'
 clearInterval(timer);if(!paused)timer=setInterval(()=>{if(!document.hidden&&!d.open&&!location.hash&&!$('top').classList.contains('hide')&&!$('frame').contains(document.activeElement))slide(index+1)},5000)
}
let start
$('frame').onpointerdown=e=>start=e.clientX
$('frame').onpointerup=e=>{let dx=start-e.clientX;if(Math.abs(dx)>45)slide(index+Math.sign(dx),Math.sign(dx))}
function calendar(){
 let now=new Date(),week='',date
 for(let j=0;j<7;j++){let delta=j-(now.getDay()+6)%7,x=new Date(now.getFullYear(),now.getMonth(),now.getDate()+delta)
 if(delta===day)date=x
 week+='<button class="'+(day===delta?'selected':'')+'" onclick="day='+delta+';calendar()"><small>'+'一二三四五六日'[j]+'</small>'+(delta?x.getDate():'今')+'</button>'}
 $('calendar').innerHTML='<header><strong>'+ (date.getMonth()+1)+'月'+date.getDate()+'日 · '+city+'</strong><small>本周日历 · 数据示例</small></header><div id="week">'+week+'</div><div class="weather">☼　'+cities[city][3]+'　 空气质量 '+cities[city][4]+'</div><a href="'+link(1)+'"><b>快讯</b>'+items()[1][1]+' ›</a><button onclick="panel(3)"><b>预约</b>'+(day?'当日暂无安排':'19:00　羽毛球馆 · 2 号场')+'</button>'
}
function switchCity(v){
 city=localStorage.cityName=v;$('city').value=v;$('search').placeholder='搜索'+v+'的笔记、博主'
 for(let n of notes)if(n.user!=='我'){n.title=n.title.replace(/长春|哈尔滨|杭州|深圳/g,v).replace(/桂林路|湖滨路|东门老街|中央大街/g,cities[v][1]);n.user=n.user.replace(/长春|哈尔滨|杭州|深圳/g,v)}
 slide(0,0);calendar();render()
}
const names='附近美食 咖啡茶饮 团购套餐 运动场馆 限时抢券 好友拼团 积分商城 景点购票 城市资讯 便民服务 公共设施 城市探索 生活地图 生活订阅'.split(' ')
$('quick').innerHTML=names.map((s,i)=>'<button onclick="panel('+i+')"><b>'+[...'🍜☕🍱🏸🎟👥🎁🏞📰🏠🚏🧭🗺🔔'].filter(x=>x!=='️')[i]+'</b>'+s+'</button>').join('')
function popup(title,body){
 d.innerHTML='<aside><button onclick="d.close()">×</button><h2>'+title+'</h2>'+body+'</aside>';if(!d.open)d.showModal()
}
function panel(i){
 let [park,street,spot]=cities[city]
 let list=['附近餐厅|热门美食','独立咖啡馆|手作面包','双人套餐 · 99 元','今日 19:00 · 羽毛球馆 2 号场','星期五消费券','双人拼团','我的积分 · 120',spot+' · 门票预约','', '办事指南|服务网点','公共洗手间 · 300 m|停车场 · 500 m',park+' → '+street,park+' · 公园|'+street+' · 商圈','区域快讯|优惠提醒|预约通知','供水检修通知|今日预约提醒','我的预约|生活订阅|城市生活账单'][i].split('|')
 if(i===0||i===1){page(false);tab='美食';render();$('tabs').scrollIntoView();return}
 let html=list.map((v,j)=>i===13?'<label class="entry"><input type="checkbox" '+(localStorage[city+j]==='on'?'checked':'')+' onchange="localStorage[city+'+j+']=this.checked?\'on\':\'off\'">'+v+'</label>':'<div class="entry">'+v+'</div>').join('')
 if(i===8||i===4||i===14)html=items().map((x,j)=>'<a class="entry" onclick="d.close()" href="'+link(j)+'">'+esc(x[0])+' · '+esc(x[1])+'</a>').join('')+(i===14?'<button class="entry" onclick="panel(3)">今日预约提醒</button>':'')
 if(i===15)html='<button class="entry" onclick="panel(3)">我的预约</button><button class="entry" onclick="panel(13)">生活订阅</button><div class="entry">本月账单 · ¥ 232</div><button class="entry" onclick="admin()">轮播管理（本地后台）</button>'
 popup(names[i]||['消息中心','个人中心'][i-14],html+'<small>'+city+' · 原型示例</small>')
}
function admin(){
 popup(city+' · 轮播管理','<form id="publish"><textarea required maxlength="7" placeholder="标题，最多 7 字"></textarea><textarea required maxlength="20" placeholder="摘要"></textarea><textarea required placeholder="详情正文"></textarea><button class="cta">发布到首页</button>仅保存在本浏览器</form>')
 $('publish').onsubmit=e=>{e.preventDefault();localStorage.promos=JSON.stringify([...saved(),[city,...Array.from(d.querySelectorAll('textarea'),x=>x.value)]]);d.close();page(false);slide(items().length-1)}
}
function route(){
 let [,v,i]=decodeURI(location.hash).split('/'),active=location.hash.startsWith('#story/')&&Object.hasOwn(cities,v)
 if(active&&city!==v)switchCity(v)
 let item=items()[i];active=active&&Array.isArray(item)
 $('story').hidden=!active;document.querySelector('main').hidden=!!active
 if(active){$('story').innerHTML='<a href="#">← 返回首页</a><h1>'+esc(item[0])+'</h1><b>'+city+' · '+esc(item[1])+'</b><p>'+esc(item[2])+'</p><small>本地演示内容</small>';scrollTo(0,0)}
}
function skin(ice){document.body.classList.toggle('ice',ice);$('theme').textContent=ice?'☀ 暖橙':'❄ 冰雪';localStorage.skin=ice?'ice':'orange'}
$('theme').onclick=()=>skin(!document.body.classList.contains('ice'))
$('city').onchange=e=>{location.hash='';switchCity(e.target.value)}
$('city').innerHTML=Object.keys(cities).map(v=>'<option>'+v+'</option>').join('')
skin(localStorage.skin==='ice');switchCity(city);onhashchange=route;route()
