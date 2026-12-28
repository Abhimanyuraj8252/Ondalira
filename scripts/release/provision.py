#!/usr/bin/env python3
"""Owner-only GitHub release setup. Run on a trusted computer with a backed-up PKCS12 key."""
import base64
import getpass
import hashlib
import json
import os
from pathlib import Path
import subprocess
import sys

REPO = 'Abhimanyuraj8252/Ondalira'
ENVIRONMENT = 'release'

def run(*cmd, data=None, env=None):
    return subprocess.run(cmd, input=data, env=env, stdout=subprocess.PIPE, check=True).stdout

def api(path, method='GET', body=None):
    result=run('gh','api','--method',method,path,data=None if body is None else json.dumps(body).encode(),
               *([] if body is None else ['--input','-']))
    return json.loads(result or b'{}')

def main():
    if len(sys.argv)!=3:
        raise SystemExit('Usage: provision.py /absolute/path/to/backed-up.p12 key_alias')
    path=Path(sys.argv[1]).resolve(strict=True)
    if Path(__file__).resolve().parents[2] in path.parents or path.stat().st_size > 35000:
        raise SystemExit('Use a PKCS12 file outside the repository, under 35 KB')
    user=api('user')
    if user['login'].lower()!=REPO.split('/')[0].lower(): raise SystemExit('Owner login required')
    repo='repos/'+REPO
    if not api(repo)['permissions']['admin']: raise SystemExit('Repository administration access required')
    settings=repo+'/environments'
    current=api(settings+"?per_page=100")
    if current["total_count"]>len(current["environments"]): raise SystemExit("Review all environments before provisioning")
    if any(e['name'].lower()==ENVIRONMENT for e in current['environments']):
        raise SystemExit('Existing release environment found. Refusing to overwrite keys or policy.')
    password=getpass.getpass('Keystore password (also used for key): ')
    alias=sys.argv[2]
    cert=run('keytool','-exportcert','-alias',alias,'-keystore',str(path),'-storepass:env','STORE_PASSWORD',
             env=dict(os.environ,STORE_PASSWORD=password))
    fingerprint=hashlib.sha256(cert).hexdigest()
    print('Certificate SHA-256',fingerprint)
    if input('After verifying the fingerprint and offline backup, type the repository name: ')!=REPO:
        raise SystemExit('Cancelled')
    url=settings+'/'+ENVIRONMENT
    api(url,'PUT',{'reviewers':[{'type':'User','id':user['id']}],
                   'deployment_branch_policy':{'protected_branches':False,'custom_branch_policies':True}})
    api(url+'/deployment-branch-policies','POST',{'type':'tag','name':'v*'})
    for key,value in {'ANDROID_KEYSTORE_B64':base64.b64encode(path.read_bytes()),
                      'ANDROID_STORE_PASSWORD':password.encode(),'ANDROID_ALIAS':alias.encode(),
                      'ANDROID_CERT_SHA256':fingerprint.encode()}.items():
        run('gh','secret','set',key,'--repo',REPO,'--env',ENVIRONMENT,data=value)
    print('Environment configured. Keep the original file and password in secure offline storage.')
if __name__=='__main__': main()
