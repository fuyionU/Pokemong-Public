/* node review.cjs <camera-stills> <v2 files> <output> [portable]
   The default doc uses local MP4 siblings and embeds all photographs.
   The portable edition also bundles the films for a single-file handoff. */
const sharp=require('sharp'),fs=require('node:fs'), assert=require('node:assert/strict'),path=require('node:path')
const [stills,oldDir,out,variant]=process.argv.slice(2)
const names=['gate','bridge','jetty','market','steps','crest','station','sky','mill','town']
const phases=['6.25','12','17.75','19.5','23.5','23.5-clear','23.5-moon','23.5-dry']
const url = buffer=>'data:image/webp;base64,'+buffer.toString('base64')
async function make(){
 const pics={}
 for(const id of names){
   const map={thumbs:[]};pics[id]=map
   await Promise.all(phases.map(async (phase,i)=>{
     const file=path.join(stills,id+'-'+phase+'.png')
     const input=sharp(file)
     const {width,height}=await input.metadata()
     assert.deepEqual([width,height],[1280,720])
     const key=i<5?i:phase.split('-')[1]
     map[key]=url(await input.clone().webp({quality:93,effort:5,smartSubsample:true}).toBuffer())
     if(i<5)map.thumbs[i]=url(await input.clone().resize(256,144).webp({quality:81}).toBuffer())
   }))
   const old=path.join(oldDir,id+'.png')
   if(fs.existsSync(old))map.old=url(await sharp(old).resize(1280,720).webp({quality:93,effort:5}).toBuffer())
   assert.equal(new Set(phases.map((p,i)=>map[i<5?i:p.split('-')[1]])).size,8)
 }
 let src=fs.readFileSync(path.join(__dirname,'review.tpl'),'utf8').replace('__VISUALS__',()=>JSON.stringify(pics))
 assert(!src.includes('__VISUALS__'))
 if(variant==='portable'){
   let films=''
   for(const id of ['walk','cycle']){
     const movie=fs.readFileSync(path.join(path.dirname(out),id+'.mp4'))
     films+='<script type="application/octet-stream" id="file-'+id+'">'+movie.toString('base64')+'</script>\n'
   }
   src=src.replace('<script id="images"',()=>films+'<script id="images"').replace('const filmUrl=k=>movies[k].file',`
const urls={}
function filmUrl(k){
 if(urls[k])return urls[k]
 const raw=document.getElementById('file-'+k).textContent
 const part=[]
 for(let i=0;i<raw.length;i+=65536){
   let chunk=atob(raw.slice(i,i+65536))
   let buffer=new Uint8Array(chunk.length)
   for(let j=0;j<chunk.length;j++)buffer[j]=chunk.charCodeAt(j)
   part.push(buffer)
 }
 return urls[k]=URL.createObjectURL(new Blob(part,{type:'video/mp4'}))
}`)
 }
 fs.writeFileSync(out,src)
 console.log(out,fs.statSync(out).size,'bytes',names.length,'views',phases.length,'variants')
}
make().catch(e=>{console.error(e);process.exitCode=1})
