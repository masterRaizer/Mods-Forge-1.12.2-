import sys, json
# usage: edit.py FILE  (reads JSON list of [old,new] from stdin). Preserves the file's line endings.
p=sys.argv[1]; pairs=json.load(sys.stdin)
s=open(p,'rb').read().decode('utf-8')
for old,new in pairs:
    if old in s:
        s=s.replace(old,new,1); continue
    o2=old.replace('\n','\r\n'); n2=new.replace('\n','\r\n')
    if o2 in s:
        s=s.replace(o2,n2,1); continue
    sys.exit("NOT FOUND in %s: %r" % (p, old[:80]))
open(p,'wb').write(s.encode('utf-8'))
