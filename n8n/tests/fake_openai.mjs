// Integration-test server only. It never contacts an AI provider.
import http from 'node:http';
import crypto from 'node:crypto';
let mode='valid';
const observations=[];
const send=(res,status,body)=>{res.writeHead(status,{'Content-Type':'application/json'});res.end(JSON.stringify(body));};
http.createServer(async(req,res)=>{
 try {
  const path=req.url.replace(/^\/openai(?=\/v1\/)/,'');
  if(req.url==='/health'){send(res,200,{ok:true});return;}
  if(req.url==='/observations'){send(res,200,observations);return;}
  if(req.url==='/control' && req.method==='POST'){
   let data='';for await(const chunk of req)data+=chunk;mode=JSON.parse(data).mode;send(res,200,{mode});return;
  }
  if(req.headers.authorization!=='Bearer integration-test-only')return send(res,401,{error:'test auth required'});
  if(path==='/v1/audio/transcriptions'){
   const request=new Request('http://fake'+req.url,{method:'POST',headers:req.headers,body:req,duplex:'half'});
   const form=await request.formData();const file=form.get('file');
   const bytes=Buffer.from(await file.arrayBuffer());
   observations.push({endpoint:'transcription',path:req.url,model:form.get('model'),language:form.get('language'),format:form.get('response_format'),granularities:form.getAll('timestamp_granularities[]'),sha256:crypto.createHash('sha256').update(bytes).digest('hex')});
   if(mode==='quota')return send(res,429,{error:'simulated quota'});
   const words=mode==='missing-words'?[]:[{word:'Bonjour',start:0,end:.2},{word:'je',start:.3,end:.45},{word:'pratique',start:.55,end:.9}];
   send(res,200,{duration:1,text:'Bonjour je pratique',words,segments:[{avg_logprob:-.1}]});return;
  }
  if(path==='/v1/chat/completions'){
   let text='';for await(const chunk of req)text+=chunk;const body=JSON.parse(text);
   const content=JSON.parse(body.messages.find(item=>item.role==='user').content);
   observations.push({endpoint:'coaching',path:req.url,model:body.model,tokenLimit:body.max_completion_tokens??body.max_tokens,jsonMode:body.response_format?.type,history:content.history??null,exerciseKeys:Object.keys(content.exercise)});
   send(res,200,{choices:[{message:{content:mode==='invalid-coaching'?'not JSON':JSON.stringify({corrections:[],advice:['Conseil simulé pour le test de transport.']})}}]});return;
  }
  send(res,404,{error:'unknown test path'});
 }catch{send(res,400,{error:'invalid test request'});}
}).listen(8080,'0.0.0.0');
