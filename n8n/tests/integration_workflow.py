"""Exercise the real n8n workflow with isolated, simulated provider endpoints.
Requires Docker and Python 3. No API key, real voice or paid AI call is used.
"""
import argparse
import json
import os
from pathlib import Path
import subprocess
import tempfile
import uuid
import wave

ROOT=Path(__file__).resolve().parents[1]
IMAGE='n8nio/n8n@sha256:b4b90747b81fcda7e76550c0d3aa7f0f64917a1e9573cff40d6834eaf2e0f8ea'

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--provider',choices=['openai','groq'],default='openai')
    args=parser.parse_args()
    project='coach-n8n-test-'+uuid.uuid4().hex[:8]
    with tempfile.TemporaryDirectory(prefix='coach-n8n-') as name:
        directory=Path(name)
        filename='speaking-coach.groq.workflow.json' if args.provider=='groq' else 'speaking-coach.workflow.json'
        workflow=json.loads((ROOT/filename).read_text(encoding='utf-8'))
        workflow['id']='coach-integration-test';workflow['name']='INTEGRATION TEST ONLY - simulated provider'
        workflow['versionId']=str(uuid.uuid4())
        for node in workflow['nodes']:
            if node['name']=='Speaking Coach Webhook':
                node['credentials']={'httpHeaderAuth':{'id':'coach-test-hook','name':'Integration test webhook'}}
                node['webhookId']=str(uuid.uuid4())
                node['parameters']['path']='speaking-coach'
            if node['name'] in ['Transcribe audio','Generate coaching']:
                original=node['parameters']['url']
                expected_host='https://api.groq.com/' if args.provider=='groq' else 'https://api.openai.com/'
                if not original.startswith(expected_host):raise ValueError('Unexpected provider URL')
                node['parameters']['url']=original.replace(expected_host,'http://fake:8080/',1)
                node['credentials']={'httpHeaderAuth':{'id':'coach-test-openai','name':'Integration test fake provider'}}
        (directory/'workflow.json').write_text(json.dumps(workflow))
        (directory/'credentials.json').write_text(json.dumps([
            {'id':'coach-test-hook','name':'Integration test webhook','type':'httpHeaderAuth','data':{'name':'X-Coach-Token','value':'integration-hook-only'}},
            {'id':'coach-test-openai','name':'Integration test fake provider','type':'httpHeaderAuth','data':{'name':'Authorization','value':'Bearer integration-test-only'}}]))
        (directory/'fake.mjs').write_text((ROOT/'tests/fake_openai.mjs').read_text(encoding='utf-8'), encoding='utf-8')
        (directory/'check.mjs').write_text((ROOT/'tests/check_workflow.mjs').read_text(encoding='utf-8'), encoding='utf-8')
        with wave.open(str(directory/'audio.wav'),'wb') as audio:
            audio.setnchannels(1);audio.setsampwidth(2);audio.setframerate(16000);audio.writeframes(b'\x00\x00'*16000)
        no_proxy=','.join(filter(None,[os.environ.get('NO_PROXY',''),'fake','n8n','localhost','127.0.0.1']))
        compose={'services':{
            'n8n':{'image':IMAGE,'environment':{
                'NO_PROXY':no_proxy,'no_proxy':no_proxy,'COACH_TEST_PROVIDER':args.provider,'N8N_DIAGNOSTICS_ENABLED':'false','N8N_VERSION_NOTIFICATIONS_ENABLED':'false','N8N_TEMPLATES_ENABLED':'false',
                'EXECUTIONS_DATA_SAVE_ON_SUCCESS':'none','EXECUTIONS_DATA_SAVE_ON_ERROR':'none','EXECUTIONS_DATA_SAVE_MANUAL_EXECUTIONS':'false'},
                'volumes':['test-data:/home/node/.n8n',f'{directory.as_posix()}:/fixtures:ro']},
            'fake':{'image':IMAGE,'entrypoint':['node','/fixtures/fake.mjs'],
                'volumes':[f'{directory.as_posix()}:/fixtures:ro']}},
            'volumes':{'test-data':{}},'networks':{'default':{'internal':True}}}
        (directory/'compose.json').write_text(json.dumps(compose))
        docker=['docker']
        if os.name!='nt' and Path('/var/run/docker.sock').exists():docker+=['--host=unix:///var/run/docker.sock']
        command=docker+['compose','-f',str(directory/'compose.json'),'-p',project]
        # Docker containers must be able to read these synthetic fixtures on Linux.
        directory.chmod(0o755)
        for file in directory.iterdir():file.chmod(0o644)
        with (directory/'runtime.log').open('w') as log:
            def run(*args):
                subprocess.run(command+list(args),stdout=log,stderr=subprocess.STDOUT,check=True,timeout=180)
            try:
                run('run','--rm','--entrypoint','sh','n8n','-c',
                    'n8n import:credentials --input=/fixtures/credentials.json && n8n import:workflow --input=/fixtures/workflow.json && n8n publish:workflow --id=coach-integration-test')
                run('up','-d')
                run('exec','-T','n8n','node','/fixtures/check.mjs')
                print('PASS: '+args.provider+' workflow executed in the real n8n engine with isolated simulated AI endpoints (no real voice recognition or paid call).')
            except Exception:
                log.flush()
                # Runtime log contains only synthetic fixtures; show a bounded tail on failure.
                try:
                    subprocess.run(command+['logs','--tail','20'],stdout=log,stderr=subprocess.STDOUT,timeout=15)
                except subprocess.SubprocessError:pass
                log.flush();print((directory/'runtime.log').read_text(encoding='utf-8')[-4000:])
                raise
            finally:
                subprocess.run(command+['down','-v','--remove-orphans'],stdout=log,stderr=subprocess.STDOUT,timeout=60,check=True)

if __name__=='__main__':main()
