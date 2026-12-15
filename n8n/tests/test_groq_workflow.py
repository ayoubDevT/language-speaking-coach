import importlib.util
import json
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
spec = importlib.util.spec_from_file_location('groq_builder', ROOT / 'scripts/build_groq_workflow.py')
builder = importlib.util.module_from_spec(spec)
spec.loader.exec_module(builder)


class GroqWorkflowTest(unittest.TestCase):
    def setUp(self):
        self.original = json.loads((ROOT / 'speaking-coach.workflow.json').read_text(encoding='utf-8'))
        self.workflow = builder.build_groq(self.original)
        self.nodes = {node['name']: node for node in self.workflow['nodes']}

    def test_export_keeps_shared_analysis_and_history_contract(self):
        exported = json.loads((ROOT / 'speaking-coach.groq.workflow.json').read_text(encoding='utf-8'))
        self.assertEqual(self.workflow, exported)
        self.assertEqual(self.original['connections'], self.workflow['connections'])
        for name in ['Normalize transcript', 'Build response', 'Return report']:
            original = next(node for node in self.original['nodes'] if node['name'] == name)
            self.assertEqual(original, self.nodes[name])
        self.assertEqual('speaking-coach', self.original['nodes'][0]['parameters']['path'])

    def test_groq_urls_models_timestamps_and_webhook(self):
        hook = self.nodes['Speaking Coach Webhook']['parameters']
        self.assertEqual('speaking-coach-groq', hook['path'])
        self.assertEqual('headerAuth', hook['authentication'])
        stt = self.nodes['Transcribe audio']['parameters']
        self.assertEqual('https://api.groq.com/openai/v1/audio/transcriptions', stt['url'])
        params = stt['bodyParameters']['parameters']
        self.assertIn({'name': 'model', 'value': 'whisper-large-v3'}, params)
        self.assertIn({'name': 'response_format', 'value': 'verbose_json'}, params)
        self.assertEqual(['word', 'segment'], [p['value'] for p in params if p.get('name') == 'timestamp_granularities[]'])
        coaching = self.nodes['Generate coaching']['parameters']
        self.assertEqual('https://api.groq.com/openai/v1/chat/completions', coaching['url'])
        self.assertIn('model:"llama-3.3-70b-versatile"', coaching['jsonBody'])
        self.assertIn('max_completion_tokens:1000', coaching['jsonBody'])
        self.assertEqual('httpHeaderAuth', coaching['genericAuthType'])

    def test_export_is_inactive_and_drops_credentials_and_pinned_executions(self):
        self.original.update(active=True, id='existing', versionId='existing-version', activeVersionId='published-version', pinData={'audio': 'synthetic-private-fixture'})
        self.original['nodes'][0]['credentials'] = {'httpHeaderAuth': {'id': 'private-credential-reference'}}
        exported = builder.build_groq(self.original)
        self.assertFalse(exported['active'])
        self.assertEqual({}, exported['pinData'])
        for key in ['id', 'versionId', 'activeVersionId']:
            self.assertNotIn(key, exported)
        self.assertTrue(all('credentials' not in node for node in exported['nodes']))
        self.assertNotIn('synthetic-private-fixture', json.dumps(exported))

    def test_unexpected_base_configuration_fails_instead_of_generating_wrong_requests(self):
        coaching = next(n for n in self.original['nodes'] if n['name'] == 'Generate coaching')
        coaching['parameters']['jsonBody'] = 'changed configuration'
        with self.assertRaises(ValueError):
            builder.build_groq(self.original)


if __name__ == '__main__':
    unittest.main()
