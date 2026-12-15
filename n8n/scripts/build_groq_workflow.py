"""Build the importable Groq variant from the shared OpenAI workflow.
No credentials or network requests are used. --check detects a stale export.
"""
import argparse
from copy import deepcopy
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
TRANSCRIPTION_MODEL = 'whisper-large-v3'
COACHING_MODEL = 'llama-3.3-70b-versatile'


def build_groq(workflow):
    result = deepcopy(workflow)
    result['name'] = 'Language Speaking Coach - Groq transcription and coaching'
    result['active'] = False
    # Exports contain configuration, never execution data or credential bindings.
    result['pinData'] = {}
    for key in ['id', 'versionId', 'activeVersionId']:
        result.pop(key, None)
    seen = set()
    for node in result['nodes']:
        node.pop('credentials', None)
        params = node['parameters']
        if node['name'] == 'Speaking Coach Webhook':
            params['path'] = 'speaking-coach-groq'
            seen.add('webhook')
        elif node['name'] == 'Transcribe audio':
            params['url'] = 'https://api.groq.com/openai/v1/audio/transcriptions'
            models = [item for item in params['bodyParameters']['parameters'] if item.get('name') == 'model']
            if len(models) != 1:
                raise ValueError('Expected one transcription model setting')
            models[0]['value'] = TRANSCRIPTION_MODEL
            seen.add('transcription')
        elif node['name'] == 'Generate coaching':
            params['url'] = 'https://api.groq.com/openai/v1/chat/completions'
            body = params['jsonBody']
            if body.count('model:"gpt-4o-mini"') != 1 or body.count('max_tokens:') != 1:
                raise ValueError('Shared coaching request changed; update the Groq builder')
            params['jsonBody'] = body.replace('model:"gpt-4o-mini"', f'model:"{COACHING_MODEL}"').replace('max_tokens:', 'max_completion_tokens:')
            seen.add('coaching')
    if seen != {'webhook', 'transcription', 'coaching'}:
        raise ValueError('Missing shared workflow nodes')
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--check', action='store_true')
    args = parser.parse_args()
    expected = build_groq(json.loads((ROOT / 'speaking-coach.workflow.json').read_text(encoding='utf-8')))
    target = ROOT / 'speaking-coach.groq.workflow.json'
    if args.check:
        if not target.exists() or json.loads(target.read_text(encoding='utf-8')) != expected:
            raise SystemExit('Groq export is stale; run python n8n/scripts/build_groq_workflow.py')
        print('PASS: Groq export matches the shared workflow; no credentials or live request used.')
    else:
        target.write_text(json.dumps(expected, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
        print('Generated speaking-coach.groq.workflow.json (inactive, without credentials).')


if __name__ == '__main__':
    main()
