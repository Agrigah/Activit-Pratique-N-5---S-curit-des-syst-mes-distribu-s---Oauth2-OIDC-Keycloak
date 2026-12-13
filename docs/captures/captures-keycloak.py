"""Capture real local Keycloak TP screens and Newman test results; no mock data."""
import argparse, html, json, pathlib, subprocess, tempfile, sys, shutil
from playwright.sync_api import sync_playwright, expect

p=argparse.ArgumentParser(); p.add_argument('--project',default='.'); args=p.parse_args()
project=pathlib.Path(args.project).resolve(); out=project/'docs'/'captures'; out.mkdir(parents=True,exist_ok=True)
collection=project/'postman'/'Keycloak-TP.postman_collection.json'
if not collection.is_file(): sys.exit('Collection Postman introuvable : '+str(collection))
errors=[]
def capture(page,name):
    page.screenshot(path=str(out/(name+'.png')),full_page=True,animations='disabled'); print('Capture :',name,flush=True)
def task(name,fn):
    try: fn()
    except Exception as e:
        errors.append(name); print('NON VALIDE :',name, str(e).splitlines()[0][:180],flush=True)
def login(page,user,password):
    page.locator('#username').fill(user); page.locator('#password').fill(password); page.locator('#kc-login').click()
def app(browser,user,password,tag):
    ctx=browser.new_context(viewport={'width':1440,'height':950},device_scale_factor=1)
    try:
        page=ctx.new_page(); page.goto('http://localhost:4200/',wait_until='domcontentloaded'); page.locator('#username').wait_for(timeout=30000)
        if tag=='USER': capture(page,'01-login-keycloak')
        login(page,user,password); expect(page.get_by_role('heading',name=user,exact=True)).to_be_visible(timeout=30000)
        expect(page.locator('.status')).to_have_text('HTTP 200',timeout=30000); expect(page.locator('table tbody tr').first).to_be_visible(timeout=30000)
        expect(page.get_by_text('Lecture seule' if tag=='USER' else 'Lecture et modification',exact=True)).to_be_visible()
        if tag=='ADMIN': expect(page.get_by_role('button',name='Ajouter',exact=True)).to_be_visible()
        capture(page,'02-angular-user-clients' if tag=='USER' else '05-angular-admin-clients')
        for label,filename in [('Produits','03-angular-user-produits' if tag=='USER' else '06-angular-admin-produits'),('Factures','04-angular-user-factures' if tag=='USER' else '07-angular-admin-factures')]:
            def tab():
                page.get_by_role('button',name=label,exact=True).click(); expect(page.get_by_role('heading',name=label,exact=True)).to_be_visible(); expect(page.locator('table tbody tr').first).to_be_visible(timeout=30000); expect(page.locator('.status')).to_have_text('HTTP 200'); capture(page,filename)
            task(filename,tab)
    finally: ctx.close()
def admin(browser):
    ctx=browser.new_context(viewport={'width':1440,'height':950}); page=ctx.new_page()
    try:
        page.goto('http://localhost:8180/admin/',wait_until='domcontentloaded'); page.locator('#username').wait_for(timeout=30000); login(page,'admin','admin123')
        page.wait_for_url('**/console/**',timeout=30000)
        for route,filename,needle in [('clients','08-keycloak-clients','angular-client'),('users','09-keycloak-users','user1'),('roles','10-keycloak-roles','ADMIN')]:
            def section():
                page.goto('http://localhost:8180/admin/master/console/#/microservices-realm/'+route,wait_until='domcontentloaded'); expect(page.get_by_text(needle,exact=True).first).to_be_visible(timeout=15000); capture(page,filename)
            task(filename,section)
    finally: ctx.close()
def tests(browser):
    npx=shutil.which('npx.cmd') or shutil.which('npx')
    if not npx: raise RuntimeError('Node.js / npx introuvable. Installer Node.js ou utiliser Postman Runner.')
    with tempfile.TemporaryDirectory() as tmp:
        raw=pathlib.Path(tmp)/'newman.json'
        # The raw report can contain credentials and JWTs. It stays in a temporary folder only.
        cmd=[npx,'--yes','newman','run',str(collection),'--reporters','json','--reporter-json-export',str(raw)]
        print('Execution reelle des tests Newman...',flush=True)
        result=subprocess.run(cmd,cwd=str(project),stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,timeout=300)
        if not raw.is_file(): raise RuntimeError('Newman n’a pas produit de rapport JSON (code '+str(result.returncode)+').')
        run=json.loads(raw.read_text(encoding='utf-8'))['run']
        rows=[]
        for e in run.get('executions',[]):
            name=e.get('item',{}).get('name','Test'); status=(e.get('response') or {}).get('code','—'); assertions=e.get('assertions',[])
            passed=sum(not a.get('error') and not a.get('skipped') for a in assertions); failed=sum(bool(a.get('error')) for a in assertions); skipped=sum(bool(a.get('skipped')) for a in assertions)
            state='ECHEC' if failed or e.get('requestError') or status=='—' else ('OK' if passed and not skipped else 'A VERIFIER')
            rows.append({'name':name,'http':status,'passed':passed,'failed':failed,'skipped':skipped,'state':state})
        stats=run.get('stats',{}); a=stats.get('assertions',{}); request=stats.get('requests',{})
        total=a.get('total',0); failed=a.get('failed',0); skipped=a.get('pending',0); summary={'requests':request.get('total',len(rows)),'request_failures':request.get('failed',0),'assertions':total,'failed':failed,'pending':skipped,'exit_code':result.returncode,'results':rows}
        (out/'newman-resultats-sans-secrets.json').write_text(json.dumps(summary,ensure_ascii=False,indent=2),encoding='utf-8')
        esc=lambda v:html.escape(str(v)); body=''.join('<tr><td>'+esc(r['name'])+'</td><td>'+esc(r['http'])+'</td><td>'+esc(r['passed'])+'</td><td>'+esc(r['failed'])+'</td><td>'+esc(r['state'])+'</td></tr>' for r in rows)
        doc='''<!doctype html><html lang="fr"><meta charset="utf-8"><style>body{font:17px Arial;margin:36px;color:#142638;background:#f1f5f9}h1{margin-bottom:10px}p{line-height:1.5}table{width:100%;border-collapse:collapse;background:white}td,th{padding:12px;border-bottom:1px solid #dbe3eb;text-align:left}th{background:#17344e;color:white}small{color:#53657a}</style><h1>Keycloak TP — Résultats réels Newman</h1><small>Collection Postman exécutée sur localhost — données sensibles exclues</small>'''+f'<p>Requêtes : {esc(summary["requests"])} | Assertions : {esc(total)} | Échecs : {esc(failed)} | Erreurs requêtes : {esc(summary["request_failures"])} | Code Newman : {esc(result.returncode)}</p><table><thead><tr><th>Requête</th><th>HTTP</th><th>Assertions OK</th><th>Échecs</th><th>État</th></tr></thead><tbody>{body}</tbody></table></html>'
        report=out/'newman-resultats.html'; report.write_text(doc,encoding='utf-8'); page=browser.new_page(viewport={'width':1440,'height':1000}); page.goto(report.as_uri()); capture(page,'11-newman-resultats'); page.close()
        if result.returncode: errors.append('Newman : tests en echec (voir rapport)')
with sync_playwright() as pw:
    browser=pw.chromium.launch(headless=True)
    task('Angular USER',lambda:app(browser,'user1','User123!','USER'))
    task('Angular ADMIN',lambda:app(browser,'admin1','Admin123!','ADMIN'))
    task('Console Keycloak',lambda:admin(browser))
    task('Tests Newman',lambda:tests(browser))
    browser.close()
print('\nDossier :',out)
if errors: print('A verifier :', '; '.join(errors)); sys.exit(1)
print('Captures automatiques terminees.')
