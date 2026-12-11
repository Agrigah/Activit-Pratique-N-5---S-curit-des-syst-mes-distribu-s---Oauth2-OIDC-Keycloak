import { Component } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { bootstrapApplication } from '@angular/platform-browser';
import Keycloak from 'keycloak-js';

@Component({selector:'app-root', standalone:true, imports:[CommonModule,FormsModule], templateUrl:'./app.html'})
class AppComponent {
  kc = new Keycloak({url:'http://localhost:8180',realm:'microservices-realm',clientId:'angular-client'});
  ready=false; authenticated=false; admin=false; username=''; roles:string[]=[];
  tab='customers'; rows:any[]=[]; status=''; error=''; busy=false;
  name=''; email=''; price:number|null=null;
  async ngOnInit() {
    try {
      this.authenticated=await this.kc.init({onLoad:'login-required',pkceMethod:'S256',checkLoginIframe:false});
      this.username=this.kc.tokenParsed?.['preferred_username'] || '';
      this.roles=this.kc.realmAccess?.roles || [];
      this.admin=this.kc.hasRealmRole('ADMIN');
      this.ready=true;
      if(this.authenticated) await this.load('customers');
    } catch(e) {this.ready=true;this.error='Connexion Keycloak impossible : '+String(e);}
  }
  async login(){await this.kc.login();}
  async logout(){await this.kc.logout({redirectUri:location.origin+'/'});}
  async api(path:string,method='GET',body?:unknown) {
    await this.kc.updateToken(15);
    const response=await fetch('/api/'+path,{method,headers:{Authorization:'Bearer '+this.kc.token,'Content-Type':'application/json'},body:body===undefined?undefined:JSON.stringify(body)});
    this.status='HTTP '+response.status;
    if(!response.ok) throw new Error('HTTP '+response.status);
    return response.status===204?null:response.json();
  }
  async load(tab:string) {
    this.tab=tab;this.rows=[];this.error='';this.busy=true;
    try {this.rows=await this.api(tab);}catch(e){this.error=String(e);}finally{this.busy=false;}
  }
  async add(){
    this.error='';
    try {const body=this.tab==='customers'?{name:this.name,email:this.email}:{name:this.name,price:this.price};await this.api(this.tab,'POST',body);this.name='';this.email='';this.price=null;await this.load(this.tab);this.status='Création réussie · HTTP 201';}catch(e){this.error=String(e);}
  }
  async remove(id:number){
    if(!confirm('Supprimer cet élément ?'))return;
    try {await this.api(this.tab+'/'+id,'DELETE');await this.load(this.tab);this.status='Suppression réussie · HTTP 204';}catch(e){this.error=String(e);}
  }
}
bootstrapApplication(AppComponent).catch(console.error);
