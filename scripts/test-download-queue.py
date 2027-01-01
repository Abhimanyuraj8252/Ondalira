# SPDX-License-Identifier: AGPL-3.0-or-later
"""Exercise the exact Room queue statements in SQLite."""
import re
import sqlite3
from pathlib import Path

source = (Path(__file__).resolve().parents[1] /
          'app/src/main/java/io/github/abhimanyuraj8252/ondalira/database/dao/DownloadItemDao.kt').read_text()
queries = {name:sql for _,sql,name in re.findall(
    r'@Query\(\s*("""|")(.*?)\1,?\s*\)\s*(?:suspend )?fun (\w+)', source, re.S)}
db = sqlite3.connect(':memory:')
db.execute('CREATE TABLE download_items(id INTEGER PRIMARY KEY, source TEXT, status TEXT, timeQueued INTEGER, progress INTEGER DEFAULT 0, totalBytes INTEGER DEFAULT 100, failureReason TEXT)')
for i,state in enumerate(['QUEUED','RUNNING','SUCCESS','CANCELLED','FAILED','RUNNING','RUNNING'],1):
    db.execute('INSERT INTO download_items(id,source,status,timeQueued) VALUES(?,?,?,?)',(i,'torrent' if i==6 else 'link',state,i))
def run(name, **args):
    return db.execute(queries[name], args)
def state(i):
    return run('findById', id=i).fetchone()[2]
assert run('requestPause',id=1).rowcount == 1 and state(1)=='PAUSED'
assert run('claimQueued',id=1).rowcount == 0
assert run('requestPause',id=2).rowcount == 1 and state(2)=='PAUSING'
assert run('updateRunningProgress',id=2,progress=60,total=300).rowcount == 0
assert run('resumePaused',id=2).rowcount == 0
for i in (1,2,3,4,5,6):
    assert run('requestPause',id=i).rowcount == 0
run('requeueInterrupted')
assert [state(i) for i in range(1,8)]==['PAUSED','PAUSED','SUCCESS','CANCELLED','FAILED','QUEUED','QUEUED']
assert run('retryFailed').rowcount==1 and state(1)=='PAUSED' and state(2)=='PAUSED'
assert run('resumePaused',id=1).rowcount==1
assert run('resumePaused',id=1).rowcount==0
assert run('nextQueued').fetchone()[0]==1
assert run('claimQueued',id=1).rowcount==1
assert run('claimQueued',id=1).rowcount==0
print('PASS pause, concurrent progress, restart recovery, retry, resume, claim')
db.execute("UPDATE download_items SET status='FAILED' WHERE id IN (1, 5)")
assert run('retryVisibleFailures',ids=1).rowcount==1
assert state(1)=='QUEUED' and state(5)=='FAILED'
assert run('retryVisibleFailures',ids=4).rowcount==0 and state(4)=='CANCELLED'
print('PASS retry stays inside selected IDs and skips cancelled jobs')
