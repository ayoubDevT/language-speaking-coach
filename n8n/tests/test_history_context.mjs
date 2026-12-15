// Exercises the actual workflow expressions without contacting a provider.
import assert from 'node:assert/strict';
import fs from 'node:fs';
const provider=process.argv[2]??'openai';
assert(['openai','groq'].includes(provider),'Use openai or groq');
const filename=provider==='groq'?'speaking-coach.groq.workflow.json':'speaking-coach.workflow.json';
const workflow=JSON.parse(fs.readFileSync(new URL('../'+filename,import.meta.url),'utf8'));
const normalize=new Function('$input','$',workflow.nodes.find(n=>n.name==='Normalize transcript').parameters.jsCode);
const expression=workflow.nodes.find(n=>n.name==='Generate coaching').parameters.jsonBody.slice(3,-2).trim();
const coaching=new Function('$json','return ('+expression+');');
const sample={source:'N8N',scope:'PERSONAL',language:'fr',exerciseType:'READING',level:'A2',sessionCount:2,averageFluencyScore:65,averagePronunciationScore:null,averageWordsPerMinute:115,averagePausesPerMinute:3,averageHesitationsPerMinute:2,fluencyChange:10};
function run(history) {
 const metadata={language:'fr',exerciseType:'READING',level:'A2',instruction:'Lisez',referenceText:'Bonjour',email:'private@example.com'};
 if(history!==undefined)metadata.history=history;
 const transcript={duration:1,text:'Bonjour',words:[{word:'Bonjour',start:0,end:.5}],segments:[]};
 return normalize({first:()=>({json:transcript})},()=>({first:()=>({json:{body:{metadata:JSON.stringify(metadata)}}})}))[0].json;
}
for(const history of [undefined,null]) {
 const body=JSON.parse(coaching(run(history)));
 assert.equal(JSON.parse(body.messages[1].content).history,null);
}
const supplied={...sample,email:'private@example.com',studentId:42,transcript:'Private past text',advice:['Private advice']};
const body=JSON.parse(coaching(run(supplied)));
assert.equal(body.model,provider==='groq'?'llama-3.3-70b-versatile':'gpt-4o-mini');
const user=JSON.parse(body.messages[1].content);
assert.deepEqual(user.history,sample);
assert.equal(user.exercise.email,undefined);
assert(!JSON.stringify(body).includes('private@example.com'));
assert(!JSON.stringify(body).includes('Private past text'));
assert(body.messages[0].content.includes('Do not invent earlier work'));
assert(body.messages[0].content.includes('fewer than two'));
const empty={...sample,sessionCount:0,averageFluencyScore:null,averagePronunciationScore:null,averageWordsPerMinute:null,averagePausesPerMinute:null,averageHesitationsPerMinute:null,fluencyChange:null};
assert.equal(run(empty).context.history.sessionCount,0);
assert.equal(run({...sample,scope:'CLASSROOM',sessionCount:1,fluencyChange:null}).context.history.scope,'CLASSROOM');
for(const bad of [{source:'DEMO'},{scope:'OTHER'},{language:'en'},{exerciseType:'QUESTION'},{level:'C1'},
 {sessionCount:6},{sessionCount:-1},{sessionCount:1,fluencyChange:10},{fluencyChange:101},
 {averageWordsPerMinute:-1},{averageFluencyScore:101},{averagePronunciationScore:101}]) {
 assert.throws(()=>run({...sample,...bad}),'Accepted invalid history: '+JSON.stringify(bad));
}
assert.throws(()=>run({...empty,averageFluencyScore:50}));
console.log('PASS: actual n8n expressions accept absent/empty/comparable history, reject invalid or DEMO context and whitelist numeric data. No AI call made.');
