// Runs inside the isolated integration-test container; no live AI is contacted.
import fs from 'node:fs';
import crypto from 'node:crypto';
import assert from 'node:assert/strict';
const base='http://127.0.0.1:5678';
const groq=process.env.COACH_TEST_PROVIDER==='groq';
const deadline=Date.now()+90_000;
let ready=false;
while(Date.now()<deadline){
 try{if((await fetch(base+'/healthz/readiness')).ok){ready=true;break;}}catch{}
 await new Promise(resolve=>setTimeout(resolve,500));
}
assert(ready,'n8n readiness timed out');
const binary=fs.readFileSync('/fixtures/audio.wav');
const headers={'X-Coach-Token':'integration-hook-only'};
function payload(history){
 const form=new FormData();form.append('metadata',JSON.stringify({language:'fr',exerciseType:'QUESTION',level:'B1',instruction:'Présentez-vous',referenceText:null,history}));
 form.append('audio',new Blob([binary],{type:'audio/wav'}),'test.wav');return form;
}
// HTTP readiness can precede registration of published production webhooks.
let unauthorized;
while(Date.now()<deadline) {
 unauthorized=await fetch(base+'/webhook/speaking-coach',{method:'POST',body:payload()});
 if(unauthorized.status!==404)break;
 await unauthorized.text();
 await new Promise(resolve=>setTimeout(resolve,500));
}
assert(unauthorized && [401,403].includes(unauthorized.status),'Published webhook must become available and require authentication');
const response=await fetch(base+'/webhook/speaking-coach',{method:'POST',headers,body:payload()});
const result=await response.json();
assert.equal(response.status,200,JSON.stringify(result));assert.equal(result.transcript,'Bonjour je pratique');
assert.equal(result.words.length,3);assert(result.advice.length);assert.equal(result.duration,1);
const observations=await (await fetch('http://fake:8080/observations')).json();
const stt=observations.find(item=>item.endpoint==='transcription');
assert.equal(stt.sha256,crypto.createHash('sha256').update(binary).digest('hex'),'Audio bytes changed');
assert.equal(stt.language,'fr');assert.equal(stt.model,groq?'whisper-large-v3':'whisper-1');
assert.equal(stt.path,groq?'/openai/v1/audio/transcriptions':'/v1/audio/transcriptions');
assert.equal(stt.format,'verbose_json');
assert.deepEqual(stt.granularities.toSorted(),['segment','word']);
assert(observations.some(item=>item.jsonMode==='json_object'));
const firstCoaching=observations.find(item=>item.endpoint==='coaching');
assert.equal(firstCoaching.model,groq?'llama-3.3-70b-versatile':'gpt-4o-mini');
assert.equal(firstCoaching.path,groq?'/openai/v1/chat/completions':'/v1/chat/completions');
assert.equal(firstCoaching.tokenLimit,1000);
assert.equal(observations.find(item=>item.endpoint==='coaching').history,null);
const history={source:'N8N',scope:'PERSONAL',language:'fr',exerciseType:'QUESTION',level:'B1',sessionCount:2,averageFluencyScore:65,averagePronunciationScore:null,averageWordsPerMinute:115,averagePausesPerMinute:3,averageHesitationsPerMinute:2,fluencyChange:10};
const personalized=await fetch(base+'/webhook/speaking-coach',{method:'POST',headers,body:payload({...history,email:'must-not-forward@example.com',studentId:42,transcript:'Must not forward old text'})});
assert.equal(personalized.status,200);assert((await personalized.json()).advice.length);
const afterHistory=await (await fetch('http://fake:8080/observations')).json();
const coaching=afterHistory.filter(item=>item.endpoint==='coaching').at(-1);
assert.deepEqual(coaching.history,history,'Coaching did not receive the bounded numeric context');
assert(!coaching.exerciseKeys.includes('history'));
for(const invalid of [{...history,source:'DEMO'},{...history,sessionCount:6}]) {
 const rejected=await fetch(base+'/webhook/speaking-coach',{method:'POST',headers,body:payload(invalid)});
 const text=await rejected.text();let data;try{data=JSON.parse(text);}catch{}
 assert(rejected.status>=400 || !data || !data.words,'Invalid progress context accepted');
}

for(const mode of ['missing-words','invalid-coaching','quota']){
 await fetch('http://fake:8080/control',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({mode})});
 const response=await fetch(base+'/webhook/speaking-coach',{method:'POST',headers,body:payload()});
 const text=await response.text();let body;try{body=JSON.parse(text);}catch{}
 assert(response.status>=400 || !body || !body.words,'Invalid provider result accepted: '+mode);
}
console.log('PASS: real n8n engine, header auth, unchanged WAV multipart, word+segment timestamps, coaching JSON, optional sanitized progress history and provider error handling. AI responses were SIMULATED; no live transcription tested.');
