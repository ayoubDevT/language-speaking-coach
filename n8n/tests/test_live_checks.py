import importlib.util
import io
import tempfile
import unittest
import wave
from pathlib import Path
from unittest.mock import patch

path=Path(__file__).resolve().parents[1]/'scripts/test_live_analysis.py'
spec=importlib.util.spec_from_file_location('live_check',path)
live=importlib.util.module_from_spec(spec);spec.loader.exec_module(live)

def report():
 return {'source':'N8N','sessionId':1,'duration':1,'transcript':'bonjour','words':[{'text':'bonjour','start':0,'end':.8}],
         'confidence':None,'metrics':{'fluencyScore':60,'wordsPerMinute':60},'corrections':[],'advice':['Pratiquez.']}

class LiveChecksTest(unittest.TestCase):
 def test_rejects_demo_wrong_session_and_bad_timing(self):
  for change in [{'source':'DEMO'},{'sessionId':2},{'words':[]},{'words':[{'text':'bonjour','start':.9,'end':.8}]}]:
   with self.subTest(change=change),self.assertRaises(live.CheckFailed):live.validate_report({**report(),**change},1)
 def test_rejects_misleading_metrics_and_empty_advice(self):
  for change in [{'advice':[]},{'metrics':{'fluencyScore':50,'wordsPerMinute':100}},{'duration':float('nan')},{'confidence':True}]:
   with self.subTest(change=change),self.assertRaises(live.CheckFailed):live.validate_report({**report(),**change},1)
 def test_accepts_real_source_contract_without_confidence(self):
  self.assertEqual(1,live.validate_report(report(),1))
 def test_reads_wav_and_multipart_preserves_audio(self):
  with tempfile.TemporaryDirectory() as name:
   file=Path(name)/'speech.wav'
   with wave.open(str(file),'wb') as audio:
    audio.setnchannels(1);audio.setsampwidth(2);audio.setframerate(16000);audio.writeframes(b'\x00\x00'*16000)
   duration,mime=live.audio_info(file);self.assertEqual((duration,mime),(1,'audio/wav'))
   body,content_type=live.multipart(file,mime);self.assertIn(file.read_bytes(),body);self.assertIn('boundary=',content_type)
 def test_history_sharing_requires_its_own_opt_in(self):
  with tempfile.TemporaryDirectory() as name:
   file=Path(name)/'speech.wav';file.write_bytes(b'synthetic-test-audio')
   without,_=live.multipart(file,'audio/wav')
   with_history,_=live.multipart(file,'audio/wav',True)
   self.assertNotIn(b'name="historyConsent"',without)
   self.assertIn(b'name="historyConsent"\r\n\r\ntrue\r\n',with_history)
   self.assertIn(file.read_bytes(),with_history)
 def test_checks_context_consent_and_language_without_retrying(self):
  class TestApi:
   def __init__(self,history):self.history=history;self.posts=0
   def request(self,path,payload=None,**kwargs):
    if path=='/auth/login':return {'role':'STUDENT'}
    if path=='/analysis/config':return {'mode':'n8n'}
    if path=='/sessions':return {'id':1}
    value={**report(),'history':self.history}
    if path.endswith('/analysis') and payload is not None:self.posts+=1;return value
    if path.endswith('/analysis'):return {'status':'COMPLETED','report':value}
    raise AssertionError(path)
  valid={'source':'N8N','scope':'PERSONAL','language':'fr','sessionCount':0}
  cases=[(True,None),(True,{**valid,'source':'DEMO'}),(True,{**valid,'sessionCount':6}),
         (True,{**valid,'sessionCount':True}),(True,{**valid,'language':'en'}),(False,valid)]
  for consent,history in cases:
   with self.subTest(consent=consent,history=history),patch.object(live,'multipart',return_value=(b'audio','multipart/form-data')):
    api=TestApi(history)
    with self.assertRaises(live.CheckFailed):live.run(api,Path('unused'),1,'audio/wav','user@example.com','unused','fr',consent)
    self.assertEqual(1,api.posts)
  with patch.object(live,'multipart',return_value=(b'audio','multipart/form-data')):
   api=TestApi(valid)
   self.assertTrue(live.run(api,Path('unused'),1,'audio/wav','user@example.com','unused','fr',True)['report_persisted'])
   self.assertEqual(1,api.posts)
 def test_refuses_demo_before_creating_session_or_sending_audio(self):
  class DemoApi:
   calls=[]
   def request(self,path,payload=None,**kwargs):
    self.calls.append(path)
    return {'role':'STUDENT'} if path=='/auth/login' else {'mode':'demo'}
  api=DemoApi()
  with self.assertRaises(live.CheckFailed):live.run(api,Path('unused'),1,'audio/wav','user@example.com','unused','fr')
  self.assertNotIn('/sessions',api.calls)
 def test_checks_saved_report_without_automatic_analysis_retry(self):
  class TestApi:
   calls=[]
   def request(self,path,payload=None,**kwargs):
    self.calls.append((path,payload is not None))
    if path=='/auth/login':return {'role':'STUDENT'}
    if path=='/analysis/config':return {'mode':'n8n'}
    if path=='/sessions':return {'id':1}
    if path.endswith('/analysis') and payload is not None:return report()
    if path.endswith('/analysis'):return {'status':'COMPLETED','report':report()}
    raise AssertionError(path)
  api=TestApi()
  with patch.object(live,'multipart',return_value=(b'audio','multipart/form-data')):
   result=live.run(api,Path('unused'),1,'audio/wav','user@example.com','unused','fr')
  self.assertTrue(result['report_persisted']);self.assertFalse(result['three_minute_audio_tested'])
  self.assertEqual(1,sum(path.endswith('/analysis') and post for path,post in api.calls))

if __name__=='__main__':unittest.main()
