"""Run one paid, explicitly consented analysis of a user-supplied speech file.
Uses only the Python standard library. Never retries an analysis automatically.
"""
import argparse
import getpass
import http.cookiejar
import json
import math
from pathlib import Path
import subprocess
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid
import wave

class CheckFailed(Exception):
    pass

class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None

class Api:
    def __init__(self, base):
        self.base = base.rstrip('/') + '/api'
        self.opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()), NoRedirect())

    def request(self, path, payload=None, *, content_type='application/json', timeout=15):
        headers = {}
        if payload is not None:
            csrf = self.request('/auth/csrf')
            headers[csrf['headerName']] = csrf['token']
            headers['Content-Type'] = content_type
            if not isinstance(payload, bytes):
                payload = json.dumps(payload).encode('utf-8')
        req = urllib.request.Request(self.base + path, data=payload, headers=headers)
        try:
            with self.opener.open(req, timeout=timeout) as response:
                return json.load(response)
        except urllib.error.HTTPError as exc:
            # Do not print response bodies: a misconfigured upstream may expose secrets.
            raise CheckFailed(f'HTTP {exc.code} pour {path}. Vérifiez la configuration et les droits ; aucun nouvel essai automatique.') from None
        except (urllib.error.URLError, TimeoutError, json.JSONDecodeError):
            raise CheckFailed('Service inaccessible, délai dépassé ou JSON invalide. Vérifiez l’historique avant de relancer : le fournisseur peut avoir traité la demande.') from None


def audio_info(path):
    if not path.is_file() or path.stat().st_size == 0 or path.stat().st_size > 20_000_000:
        raise CheckFailed('Fichier absent, vide ou supérieur à 20 000 000 octets.')
    if path.suffix.lower() == '.wav':
        try:
            with wave.open(str(path), 'rb') as audio:
                duration = audio.getnframes() / audio.getframerate()
        except (wave.Error, EOFError, ZeroDivisionError):
            raise CheckFailed('WAV PCM invalide ou non pris en charge. Réexportez en WAV PCM.') from None
        mime = 'audio/wav'
    else:
        types = {'.webm':'audio/webm', '.ogg':'audio/ogg', '.m4a':'audio/mp4', '.mp4':'audio/mp4'}
        if path.suffix.lower() not in types:
            raise CheckFailed('Utilisez WAV PCM, WebM, Ogg ou M4A/MP4.')
        mime = types[path.suffix.lower()]
        try:
            probe = subprocess.run(['ffprobe', '-v', 'error', '-show_entries', 'format=duration', '-of', 'json', str(path)], capture_output=True, timeout=15, check=True)
            duration = float(json.loads(probe.stdout)['format']['duration'])
        except (OSError, subprocess.SubprocessError, ValueError, KeyError):
            raise CheckFailed('Installez ffprobe pour ce format ou réexportez le fichier en WAV PCM.') from None
    if not math.isfinite(duration) or not 0 < duration <= 180:
        raise CheckFailed('La durée décodée doit être comprise entre 0 et 180 secondes.')
    return duration, mime


def multipart(path, mime, history_consent=False):
    boundary = 'coach-live-' + uuid.uuid4().hex
    # Never forward a user-controlled path/filename in multipart headers.
    safe_name = 'recording' + path.suffix.lower()
    prefix = f'--{boundary}\r\nContent-Disposition: form-data; name="consent"\r\n\r\ntrue\r\n'
    if history_consent:
        prefix += f'--{boundary}\r\nContent-Disposition: form-data; name="historyConsent"\r\n\r\ntrue\r\n'
    prefix += f'--{boundary}\r\nContent-Disposition: form-data; name="audio"; filename="{safe_name}"\r\nContent-Type: {mime}\r\n\r\n'
    body = prefix.encode()
    return body + path.read_bytes() + f'\r\n--{boundary}--\r\n'.encode(), 'multipart/form-data; boundary=' + boundary


def validate_report(report, session_id):
    if report.get('source') != 'N8N' or report.get('sessionId') != session_id:
        raise CheckFailed('Rapport de démonstration ou session incorrecte : test réel refusé.')
    duration = report.get('duration')
    if not isinstance(duration, (float, int)) or isinstance(duration, bool) or not math.isfinite(duration) or not 0 < duration <= 180:
        raise CheckFailed('Durée du rapport invalide.')
    if not isinstance(report.get('transcript'), str) or not report['transcript'].strip():
        raise CheckFailed('Transcription absente.')
    words = report.get('words')
    if not isinstance(words, list) or not words:
        raise CheckFailed('Horodatages des mots absents.')
    previous = 0
    for word in words:
        start, end = word.get('start'), word.get('end')
        if (not isinstance(word.get('text'), str) or not word['text'].strip()
                or any(not isinstance(x, (int, float)) or isinstance(x, bool) or not math.isfinite(x) for x in [start, end])
                or not previous <= start <= end <= duration):
            raise CheckFailed('Mots ou horodatages incohérents.')
        previous = end
    for field in ['corrections', 'advice']:
        if not isinstance(report.get(field), list) or any(not isinstance(x, str) or not x.strip() for x in report[field]):
            raise CheckFailed('Corrections ou conseils manquants / invalides.')
    if not report['advice']:
        raise CheckFailed('Aucun conseil généré.')
    metrics = report.get('metrics', {})
    score = metrics.get('fluencyScore')
    if not isinstance(score, (int, float)) or isinstance(score, bool) or not math.isfinite(score) or not 0 <= score <= 100:
        raise CheckFailed('Score de fluidité invalide.')
    expected = len(words) * 60 / duration
    rate = metrics.get('wordsPerMinute')
    if not isinstance(rate, (int, float)) or isinstance(rate, bool) or not math.isfinite(rate) or abs(rate - expected) > 0.001:
        raise CheckFailed('Débit incompatible avec les mots et la durée.')
    confidence = report.get('confidence')
    if confidence is not None and (not isinstance(confidence,(int,float)) or isinstance(confidence,bool) or not math.isfinite(confidence) or not 0 <= confidence <= 1):
        raise CheckFailed('Confiance invalide.')
    return len(words)


def run(api, path, duration, mime, email, password, language, history_consent=False):
    profile = api.request('/auth/login', {'email':email, 'password':password})
    if profile.get('role') != 'STUDENT':
        raise CheckFailed('Utilisez un compte étudiant de test.')
    if api.request('/analysis/config').get('mode') != 'n8n':
        raise CheckFailed('AI_MODE doit être n8n ; le mode démonstration est refusé.')
    session = api.request('/sessions', {'exerciseId':2 if language == 'fr' else 5, 'duration':duration, 'consent':True})
    payload, content_type = multipart(path, mime, history_consent)
    started = time.perf_counter()
    report = api.request(f'/sessions/{session["id"]}/analysis', payload, content_type=content_type, timeout=125)
    elapsed = time.perf_counter() - started
    count = validate_report(report, session['id'])
    if history_consent:
        history = report.get('history')
        if (not isinstance(history, dict) or history.get('source') != 'N8N'
                or history.get('scope') != 'PERSONAL' or type(history.get('sessionCount')) is not int
                or history.get('language') != language or not 0 <= history['sessionCount'] <= 5):
            raise CheckFailed('Résumé de progression absent ou incohérent malgré le consentement.')
    elif report.get('history') is not None:
        raise CheckFailed('Résumé de progression inattendu sans consentement dédié.')
    stored = api.request(f'/sessions/{session["id"]}/analysis')
    if stored.get('status') != 'COMPLETED' or stored.get('report') != report:
        raise CheckFailed('Le rapport retourné ne correspond pas au rapport sauvegardé.')
    if abs(duration - report['duration']) > max(1, duration * .02):
        raise CheckFailed('La durée analysée diffère sensiblement du fichier fourni ; vérifiez le workflow et le fournisseur.')
    if elapsed >= 120:
        raise CheckFailed('Rapport obtenu, mais objectif de moins de 120 secondes non respecté.')
    return {'source':'N8N','language':language,'audio_seconds':round(duration,3),'analysis_seconds':round(elapsed,3),
            'word_count':count,'report_persisted':True,'under_120_seconds':True,
            'three_minute_audio_tested':duration>=179,'scope':'one file; real provider must be configured in n8n'}


def main():
    parser=argparse.ArgumentParser(description='Test d’une analyse réelle, sans afficher le texte ni les secrets.')
    parser.add_argument('--audio',type=Path,required=True)
    parser.add_argument('--email',required=True)
    parser.add_argument('--language',choices=['fr','en'],required=True)
    parser.add_argument('--api-url',default='http://localhost:8080')
    parser.add_argument('--consent',action='store_true',help='Autorise explicitement l’envoi de ce fichier aux services configurés dans n8n.')
    parser.add_argument('--history-consent',action='store_true',help='Autorise aussi un résumé chiffré de cinq rapports réels comparables au maximum.')
    args=parser.parse_args()
    if not args.consent:parser.error('Ajoutez --consent uniquement si vous autorisez l’envoi de cet audio.')
    try:
        parsed=urllib.parse.urlsplit(args.api_url)
        if parsed.username or parsed.password or parsed.query or parsed.fragment:
            raise CheckFailed('URL API sans identifiant, requête ni fragment attendue.')
        if parsed.scheme != 'https' and not (parsed.scheme=='http' and parsed.hostname in ['localhost','127.0.0.1','::1']):
            raise CheckFailed('Utilisez HTTPS, ou HTTP sur localhost pour les tests locaux.')
        duration,mime=audio_info(args.audio)
        password=getpass.getpass('Mot de passe du compte étudiant (masqué) : ')
        result=run(Api(args.api_url),args.audio,duration,mime,args.email,password,args.language,args.history_consent)
        print(json.dumps(result,ensure_ascii=False,indent=2))
        if not result['three_minute_audio_tested']:
            print('Le délai est vérifié pour ce fichier court uniquement ; la contrainte pour trois minutes reste à mesurer.')
    except CheckFailed as exc:
        print('ÉCHEC : '+str(exc),file=sys.stderr)
        return 1
    return 0

if __name__=='__main__':
    raise SystemExit(main())
