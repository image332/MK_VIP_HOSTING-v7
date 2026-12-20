// MK VIP HOSTING backend - zero npm dependencies. Needs: node>=18, python3(+venv,pip), unzip, npm
const http=require('http'),fs=require('fs'),path=require('path'),cp=require('child_process'),crypto=require('crypto');
const PORT=process.env.PORT||8080,DATA=process.env.DATA_DIR||path.join(__dirname,'data');
fs.mkdirSync(DATA+'/projects',{recursive:true});
const sf=DATA+'/secret';if(!fs.existsSync(sf))fs.writeFileSync(sf,crypto.randomBytes(32).toString('hex'),{mode:0o600});
const SECRET=process.env.SECRET||fs.readFileSync(sf,'utf8');
const dbf=DATA+'/db.json';let db=fs.existsSync(dbf)?JSON.parse(fs.readFileSync(dbf)):{users:{},projects:{}};
const save=()=>fs.writeFileSync(dbf,JSON.stringify(db));
const E=(c,m)=>Object.assign(new Error(m),{code:c});
const running=new Map(),installing=new Set();
const hmac=s=>crypto.createHmac('sha256',SECRET).update(s).digest('base64url');
const sign=u=>{const b=Buffer.from(JSON.stringify({u,e:Date.now()+30*864e5})).toString('base64url');return b+'.'+hmac(b)};
const verify=t=>{try{const[b,s]=t.split('.');if(hmac(b)!==s)return;const o=JSON.parse(Buffer.from(b,'base64url'));return o.e>Date.now()?o.u:0}catch{return 0}};
const hash=(p,s)=>crypto.scryptSync(p,s,32).toString('hex');
const isPrem=u=>u.premium&&(!u.expiry||u.expiry>Date.now());
const lim=u=>isPrem(u)||u.admin?{projects:u.maxProjects||20,running:u.maxRunning||5,mb:u.maxMB||2000}:{projects:2,running:1,mb:100};
const pdir=id=>path.join(DATA,'projects',id),fdir=id=>path.join(pdir(id),'files');
const inside=(root,p)=>{const r=path.resolve(root,'.'+path.sep+(p||''));if(r!==path.resolve(root)&&!r.startsWith(path.resolve(root)+path.sep))throw E(400,'bad path');return r};
const du=d=>{try{return parseInt(cp.execFileSync('du',['-sk',d]).toString())/1024}catch{return 0}};
const tail=(f,n=30000)=>{try{const s=fs.statSync(f),fd=fs.openSync(f,'r'),len=Math.min(n,s.size),b=Buffer.alloc(len);fs.readSync(fd,b,0,len,s.size-len);fs.closeSync(fd);return b.toString()}catch{return''}};
const walk=(d,b=d,o=[])=>{for(const e of fs.readdirSync(d,{withFileTypes:true})){if(['.venv','node_modules','.git','__pycache__'].includes(e.name))continue;const p=path.join(d,e.name);e.isDirectory()?walk(p,b,o):o.push({path:path.relative(b,p),size:fs.statSync(p).size})}return o};
function detect(id){const f=fdir(id),p=db.projects[id],ex=n=>fs.existsSync(path.join(f,n));
 const all=walk(f).map(x=>x.path);
 p.lang=ex('package.json')?'node':(ex('requirements.txt')||all.some(x=>x.endsWith('.py')))?'python':all.some(x=>x.endsWith('.js'))?'node':'unknown';
 let c=[];if(p.lang==='node'){try{const j=JSON.parse(fs.readFileSync(f+'/package.json'));if(j.main)c.push(j.main);const m=/node\s+(\S+\.js)/.exec((j.scripts||{}).start||'');if(m)c.push(m[1])}catch{}c.push('index.js','main.js','app.js','bot.js','server.js')}
 else c=['main.py','app.py','bot.py','run.py','index.py','server.py'];
 p.entry=c.find(x=>all.includes(path.normalize(x)))||all.find(x=>!x.includes(path.sep)&&x.endsWith(p.lang==='node'?'.js':'.py'))||'';save()}
const ZPY=`import zipfile,sys,os
z=zipfile.ZipFile(sys.argv[1]);d=os.path.realpath(sys.argv[2]);mx=float(sys.argv[3])*1048576;tot=0
for i in z.infolist():
 n=i.filename.replace(chr(92),'/')
 if n.startswith('/') or '..' in n.split('/'): sys.exit(3)
 tot+=i.file_size
if tot>mx: sys.exit(4)
for i in z.infolist():
 if (i.external_attr>>16)&0o170000==0o120000: continue
 z.extract(i,d)`;
function extractZip(zip,dest,maxMB){
 try{cp.execFileSync('python3',['-c',ZPY,zip,dest,String(Math.max(maxMB,1))],{stdio:'pipe'})}
 catch(e){throw E(e.status===4?413:400,e.status===3?'unsafe zip entry':e.status===4?'zip too large when extracted':'bad zip file')}
 cp.execFileSync('find',[dest,'-type','l','-delete']);
 const top=fs.readdirSync(dest).filter(x=>x!=='__MACOSX');
 if(top.length===1&&fs.statSync(path.join(dest,top[0])).isDirectory()){const s=path.join(dest,top[0]);for(const x of fs.readdirSync(s))fs.renameSync(path.join(s,x),path.join(dest,x));fs.rmdirSync(s)}}
function status(p){return running.has(p.id)?'running':installing.has(p.id)?'installing':p.last!=null&&p.last!==0&&p.last!=='SIGTERM'&&p.last!=='SIGKILL'?'crashed':'stopped'}
const view=p=>({id:p.id,name:p.name,lang:p.lang,entry:p.entry,status:status(p),pid:running.get(p.id)?.pid||null,envKeys:Object.keys(p.env),created:p.created});
const STD=new Set(cp.execFileSync('python3',['-c','import sys;print(" ".join(sys.stdlib_module_names))']).toString().trim().split(' '));
const ALIAS={cv2:'opencv-python-headless',PIL:'pillow',telegram:'python-telegram-bot',bs4:'beautifulsoup4',yaml:'pyyaml',dotenv:'python-dotenv',sklearn:'scikit-learn',discord:'discord.py',telebot:'pyTelegramBotAPI',Crypto:'pycryptodome',serial:'pyserial',dateutil:'python-dateutil',git:'GitPython',jwt:'PyJWT',flask_cors:'flask-cors',multipart:'python-multipart',socks:'PySocks',pyrogram:'pyrogram tgcrypto',skimage:'scikit-image',attr:'attrs',magic:'python-magic',OpenSSL:'pyOpenSSL',docx:'python-docx',fitz:'pymupdf',google:'google-api-python-client',flask_sqlalchemy:'flask-sqlalchemy',pydantic_core:'pydantic',telethon:'telethon',yt_dlp:'yt-dlp',speech_recognition:'SpeechRecognition',bson:'pymongo',Image:'pillow'};
const NAME=/^(@[\w.-]+\/)?[\w][\w.-]*$/;
function pyDeps(f){const mods=new Set(),local=new Set(),files=walk(f);
 for(const r of files)for(const seg of r.path.split(path.sep))local.add(seg.replace(/\.py$/,''));
 for(const r of files)if(r.path.endsWith('.py')){const t=fs.readFileSync(path.join(f,r.path),'utf8');
  for(const m of t.matchAll(/^[ \t]*(?:from[ \t]+([A-Za-z_]\w*)[\w.]*[ \t]+import|import[ \t]+([A-Za-z_][\w.]*(?:[ \t]+as[ \t]+\w+)?(?:[ \t]*,[ \t]*[A-Za-z_][\w.]*(?:[ \t]+as[ \t]+\w+)?)*))/gm)){
   if(m[1])mods.add(m[1]);else m[2].split(',').forEach(x=>mods.add(x.trim().split(/[.\s]/)[0]))}}
 return[...mods].filter(m=>m&&!STD.has(m)&&!local.has(m)&&m!=='__future__').flatMap(m=>(ALIAS[m]||m).split(' '))}
function nodeDeps(f){const mods=new Set(),local=new Set(),B=new Set(require('module').builtinModules),files=walk(f);
 let have=[];try{const j=JSON.parse(fs.readFileSync(f+'/package.json'));have=Object.keys({...j.dependencies,...j.devDependencies})}catch{}
 for(const r of files)if(/\.(c|m)?js$/.test(r.path)){const t=fs.readFileSync(path.join(f,r.path),'utf8');
  for(const m of t.matchAll(/(?:require\(\s*|from\s+|import\s+|import\(\s*)['"]([^'"]+)['"]/g)){let n=m[1].replace(/^node:/,'');if(/^[./]/.test(n))continue;
   n=n.startsWith('@')?n.split('/').slice(0,2).join('/'):n.split('/')[0];if(!B.has(n)&&NAME.test(n)&&!have.includes(n))mods.add(n)}}
 return[...mods]}
function prepare(p){const f=fdir(p.id),ex=n=>fs.existsSync(path.join(f,n)),lf=path.join(pdir(p.id),'install.log');let cmd;
 if(p.lang==='python'){const auto=[...new Set(pyDeps(f))];fs.writeFileSync(path.join(pdir(p.id),'requirements.auto.txt'),auto.join('\n')+'\n');
  cmd='python3 -m venv --system-site-packages --without-pip .venv && ('+(ex('requirements.txt')?'.venv/bin/python -m pip install --no-input -r requirements.txt; ':'')+(auto.length?`.venv/bin/python -m pip install --no-input -r ../requirements.auto.txt; `:'')+'true)'}
 else if(p.lang==='node'){const auto=nodeDeps(f);
  cmd=(ex('package.json')?'':'npm init -y >/dev/null 2>&1; ')+'npm install --no-audit --no-fund'+(auto.length?' '+auto.join(' '):'')}
 if(!cmd){fs.writeFileSync(lf,'Nothing to install.\n');return}
 if(installing.has(p.id))throw E(409,'already installing');installing.add(p.id);
 const out=fs.openSync(lf,'w');fs.writeSync(out,'$ '+cmd+'\n');
 const c=cp.spawn('sh',['-c',cmd],{cwd:f,stdio:['ignore',out,out],env:{PATH:process.env.PATH,HOME:f}});fs.closeSync(out);
 const done=m=>{installing.delete(p.id);fs.appendFileSync(lf,m)};
 c.on('exit',code=>done(`\n[install finished, exit code ${code}]\n`));c.on('error',e=>done('\n[install error] '+e.message+'\n'))}
function heal(p,mod){const f=fdir(p.id),py=p.lang==='python',top=py?mod.split('.')[0]:mod.startsWith('@')?mod.split('/').slice(0,2).join('/'):mod.split('/')[0];
 const names=py?(ALIAS[top]||top).split(' '):[top];if(top.startsWith('.')||!names.every(n=>NAME.test(n)))return;
 p.heal=(p.heal||0)+1;const lf=path.join(pdir(p.id),'install.log'),out=fs.openSync(lf,'a');fs.writeSync(out,`\n[auto-install missing module: ${names.join(' ')}]\n`);
 installing.add(p.id);const ex=fs.existsSync(f+'/.venv/bin/python');
 const c=py?cp.spawn(ex?f+'/.venv/bin/python':'python3',['-m','pip','install','--no-input',...names],{cwd:f,stdio:['ignore',out,out],env:{PATH:process.env.PATH,HOME:f}}):cp.spawn('npm',['install','--no-audit','--no-fund',...names],{cwd:f,stdio:['ignore',out,out],env:{PATH:process.env.PATH,HOME:f}});
 fs.closeSync(out);
 c.on('exit',code=>{installing.delete(p.id);fs.appendFileSync(lf,`[auto-install exit ${code}]\n`);if(code===0)try{start(p)}catch{}});c.on('error',()=>installing.delete(p.id))}
function start(p){if(running.has(p.id))throw E(409,'already running');if(!p.entry)throw E(400,'set entry file first');
 const own=db.users[p.owner];if(own.banned)throw E(403,'banned');
 const n=[...running.keys()].filter(i=>db.projects[i].owner===p.owner).length;if(n>=lim(own).running)throw E(403,'running project limit reached');
 const f=fdir(p.id);inside(f,p.entry);if(!fs.existsSync(path.join(f,p.entry)))throw E(400,'entry file missing');
 const py=fs.existsSync(f+'/.venv/bin/python')?'.venv/bin/python':'python3',cmd=p.lang==='python'?[py,'-u',p.entry]:['node',p.entry];
 const lf=path.join(pdir(p.id),'run.log'),out=fs.openSync(lf,'a');fs.writeSync(out,`\n[${new Date().toISOString()}] START ${cmd.join(' ')}\n`);
 const c=cp.spawn('sh',['-c','ulimit -n 1024; ulimit -f 2000000; exec "$@"','sh',...cmd],{cwd:f,detached:true,stdio:['ignore',out,out],env:{PATH:process.env.PATH,HOME:f,PYTHONUNBUFFERED:'1',...p.env}});
 fs.closeSync(out);running.set(p.id,c);p.last=null;p.stopping=false;
 c.on('exit',(code,sig)=>{if(running.get(p.id)===c)running.delete(p.id);p.last=code??sig;fs.appendFileSync(lf,`\n[${new Date().toISOString()}] EXIT code=${code} signal=${sig}\n`);if(code&&!p.stopping&&(p.heal||0)<5){const t=tail(lf,4000),m=/No module named '([\w.]+)'/.exec(t)||/Cannot find module '((?:@[\w.-]+\/)?[\w.\/-]+)'/.exec(t);if(m)heal(p,m[1])}});
 c.on('error',e=>{running.delete(p.id);p.last=1;fs.appendFileSync(lf,'\n[spawn error] '+e.message+'\n')})}
function stop(p){const c=running.get(p.id);if(!c)return Promise.resolve();p.stopping=true;
 return new Promise(r=>{let t;c.once('exit',()=>{clearTimeout(t);r()});try{process.kill(-c.pid,'SIGTERM')}catch{}
  t=setTimeout(()=>{try{process.kill(-c.pid,'SIGKILL')}catch{}},5000)})}
const routes=[],R=(m,re,fn,open)=>routes.push([m,new RegExp('^'+re+'$'),fn,open]);
const readBody=(req,max=100<<20)=>new Promise((ok,no)=>{const a=[];let n=0;req.on('data',d=>{n+=d.length;if(n>max){no(E(413,'too large'));req.destroy()}else a.push(d)});req.on('end',()=>ok(Buffer.concat(a)));req.on('error',no)});
const J=b=>{try{return JSON.parse(b.toString()||'{}')}catch{throw E(400,'bad json')}};
const P=(x,id)=>{const p=db.projects[id];if(!p||(p.owner!==x.user.name&&!x.user.admin))throw E(404,'project not found');return p};
const cred=b=>{const{username:n,password:w}=J(b);if(!/^[a-zA-Z0-9_]{3,32}$/.test(n||'')||(w||'').length<6)throw E(400,'username 3-32 chars [a-zA-Z0-9_], password min 6');return[n,w]};
R('POST','/api/register',x=>{const[n,w]=cred(x.body);if(db.users[n])throw E(409,'username taken');const s=crypto.randomBytes(16).toString('hex');
 db.users[n]={name:n,salt:s,hash:hash(w,s),admin:!Object.keys(db.users).length,premium:false,expiry:0,banned:false,created:Date.now()};save();x.send(200,{token:sign(n)})},1);
R('POST','/api/login',x=>{const[n,w]=cred(x.body),u=db.users[n];if(!u||!crypto.timingSafeEqual(Buffer.from(hash(w,u.salt)),Buffer.from(u.hash)))throw E(401,'invalid credentials');if(u.banned)throw E(403,'banned');x.send(200,{token:sign(n)})},1);
R('GET','/api/me',x=>{const u=x.user;x.send(200,{username:u.name,admin:!!u.admin,premium:isPrem(u),expiry:u.expiry,limits:lim(u),usedMB:Math.round(Object.values(db.projects).filter(p=>p.owner===u.name).reduce((a,p)=>a+du(pdir(p.id)),0))})});
R('GET','/api/projects',x=>x.send(200,Object.values(db.projects).filter(p=>p.owner===x.user.name).map(view)));
R('POST','/api/projects',x=>{const u=x.user,l=lim(u),mine=Object.values(db.projects).filter(p=>p.owner===u.name);
 if(mine.length>=l.projects)throw E(403,'project limit reached');
 const used=mine.reduce((a,p)=>a+du(pdir(p.id)),0);if(used+x.body.length/1048576>l.mb)throw E(403,'storage limit reached');
 const fn=path.basename(x.q.get('filename')||'main.py'),id=crypto.randomBytes(6).toString('hex'),f=fdir(id);
 if(!/\.(py|js|zip|txt|json|env)$/i.test(fn))throw E(400,'unsupported file type');
 fs.mkdirSync(f,{recursive:true});
 try{if(/\.zip$/i.test(fn)){const z=path.join(pdir(id),'up.zip');fs.writeFileSync(z,x.body);extractZip(z,f,l.mb-used);fs.unlinkSync(z)}else fs.writeFileSync(path.join(f,fn),x.body)}
 catch(e){fs.rmSync(pdir(id),{recursive:true,force:true});throw e.code?e:E(400,'extract failed: '+e.message)}
 db.projects[id]={id,owner:u.name,name:(x.q.get('name')||fn).slice(0,60),env:{},created:Date.now(),last:null};detect(id);
 try{prepare(db.projects[id])}catch{}x.send(200,view(db.projects[id]))});
R('GET','/api/projects/([a-f0-9]+)',x=>x.send(200,view(P(x,x.p[0]))));
R('DELETE','/api/projects/([a-f0-9]+)',async x=>{const p=P(x,x.p[0]);await stop(p);delete db.projects[p.id];save();fs.rmSync(pdir(p.id),{recursive:true,force:true});x.send(200,{ok:1})});
R('PUT','/api/projects/([a-f0-9]+)/config',x=>{const p=P(x,x.p[0]),b=J(x.body);
 if(b.entry!==undefined){inside(fdir(p.id),b.entry);p.entry=b.entry}
 if(b.lang==='python'||b.lang==='node')p.lang=b.lang;
 for(const[k,v]of Object.entries(b.env||{})){if(!/^[A-Za-z_][A-Za-z0-9_]*$/.test(k))throw E(400,'bad env name');v===null?delete p.env[k]:p.env[k]=String(v)}
 save();x.send(200,view(p))});
R('POST','/api/projects/([a-f0-9]+)/install',x=>{const p=P(x,x.p[0]);prepare(p);x.send(200,view(p))});
R('POST','/api/projects/([a-f0-9]+)/start',x=>{const p=P(x,x.p[0]);p.heal=0;start(p);x.send(200,view(p))});
R('POST','/api/projects/([a-f0-9]+)/stop',async x=>{const p=P(x,x.p[0]);await stop(p);x.send(200,view(p))});
R('POST','/api/projects/([a-f0-9]+)/restart',async x=>{const p=P(x,x.p[0]);await stop(p);p.heal=0;start(p);x.send(200,view(p))});
R('GET','/api/projects/([a-f0-9]+)/logs',x=>{const p=P(x,x.p[0]);x.send(200,{log:tail(path.join(pdir(p.id),x.q.get('which')==='install'?'install.log':'run.log'))})});
R('GET','/api/projects/([a-f0-9]+)/files',x=>x.send(200,walk(fdir(P(x,x.p[0]).id))));
R('GET','/api/projects/([a-f0-9]+)/file',x=>{const f=inside(fdir(P(x,x.p[0]).id),x.q.get('path'));if(!fs.statSync(f).isFile()||fs.statSync(f).size>300000)throw E(400,'not viewable');x.send(200,{content:fs.readFileSync(f,'utf8')})});
R('PUT','/api/projects/([a-f0-9]+)/file',x=>{const p=P(x,x.p[0]),f=inside(fdir(p.id),x.q.get('path'));
 if(du(pdir(p.id))+x.body.length/1048576>lim(db.users[p.owner]).mb)throw E(403,'storage limit reached');
 fs.mkdirSync(path.dirname(f),{recursive:true});fs.writeFileSync(f,x.body);if(!p.entry)detect(p.id);x.send(200,{ok:1})});
R('DELETE','/api/projects/([a-f0-9]+)/file',x=>{const f=inside(fdir(P(x,x.p[0]).id),x.q.get('path'));fs.rmSync(f,{recursive:true,force:true});x.send(200,{ok:1})});
const adm=x=>{if(!x.user.admin)throw E(403,'admin only')};
R('GET','/api/admin/users',x=>{adm(x);x.send(200,Object.values(db.users).map(u=>({name:u.name,admin:!!u.admin,premium:isPrem(u),expiry:u.expiry,banned:!!u.banned,projects:Object.values(db.projects).filter(p=>p.owner===u.name).length})))});
R('POST','/api/admin/user',async x=>{adm(x);const b=J(x.body),u=db.users[b.username];if(!u)throw E(404,'no user');
 for(const k of['premium','banned'])if(b[k]!==undefined)u[k]=!!b[k];
 for(const k of['expiry','maxProjects','maxRunning','maxMB'])if(b[k]!==undefined)u[k]=Number(b[k]);
 if(u.banned)for(const p of Object.values(db.projects))if(p.owner===u.name)await stop(p);save();x.send(200,{ok:1})});
R('GET','/health',x=>x.send(200,{ok:1}),1);
http.createServer(async(req,res)=>{const u=new URL(req.url,'http://x'),send=(c,o)=>{res.writeHead(c,{'Content-Type':'application/json'});res.end(JSON.stringify(o))};
 try{for(const[m,re,fn,open]of routes){if(m!==req.method)continue;const mt=re.exec(u.pathname);if(!mt)continue;
  const x={req,q:u.searchParams,p:mt.slice(1),send,user:null,body:await readBody(req)};
  if(!open){const n=verify((req.headers.authorization||'').slice(7)),us=n&&db.users[n];if(!us)return send(401,{error:'auth required'});if(us.banned)return send(403,{error:'banned'});x.user=us}
  return await fn(x)}send(404,{error:'not found'})}catch(e){if(!res.headersSent)send(e.code>=400&&e.code<600?e.code:500,{error:e.message})}
}).listen(PORT,process.env.HOST||'0.0.0.0',()=>console.log('MK VIP HOSTING backend on :'+PORT));
process.on('SIGTERM',()=>{for(const c of running.values())try{process.kill(-c.pid,'SIGTERM')}catch{};process.exit(0)});
