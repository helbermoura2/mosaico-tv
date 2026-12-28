package br.com.mosaicotv;
import static org.junit.Assert.*;
import org.junit.Test;
public class MeeTubeAuthResolverTest{
 @Test public void cookieAndHash()throws Exception{
  String c="VISITOR_INFO1_LIVE=x; SAPISID=abc; SID=y";
  assertEquals("abc",MeeTubeStreamResolver.cookieValue(c,"SAPISID"));
  String h=MeeTubeStreamResolver.sapisidHash(c,1700000000L);
  assertTrue(h.startsWith("SAPISIDHASH 1700000000_"));
  assertEquals(40,h.substring(h.indexOf('_')+1).length());
  MeeTubeStreamResolver.setAuthToken("",0,"","");MeeTubeStreamResolver.setAuthCookie(c);assertFalse("cookie nao autentica (beta189)",MeeTubeStreamResolver.authenticated());
  MeeTubeStreamResolver.setAuthCookie("");MeeTubeStreamResolver.setAuthToken("",0,"","");assertFalse(MeeTubeStreamResolver.authenticated());
 }
 @Test public void leanbackTokenParse(){
  long ends=System.currentTimeMillis()+3600000;
  String cached="{\"data\":{\"a||a\":{\"accessToken\":\"tok123\",\"accessTokenServerExpiration\":"+ends+",\"identity\":{\"ownerObfuscatedGaiaId\":\"a\",\"effectiveObfuscatedGaiaId\":\"a\"}}}}";
  String last="{\"ownerObfuscatedGaiaId\":\"a\",\"effectiveObfuscatedGaiaId\":\"a\",\"identityCredentials\":{\"refreshToken\":\"ref456\"}}";
  assertTrue(MeeTubeStreamResolver.parseTokens(cached,last));
  assertTrue(MeeTubeStreamResolver.tokenValid(System.currentTimeMillis()));
  assertTrue(MeeTubeStreamResolver.authenticated());
  assertFalse(MeeTubeStreamResolver.parseTokens("null","null"));
  assertFalse(MeeTubeStreamResolver.parseTokens("{quebrado",""));
 }
 @Test public void bearerOnlyTvhtml5(){
  long now=System.currentTimeMillis();
  MeeTubeStreamResolver.setAuthToken("tok",now+3600000,"ref","");
  assertTrue(MeeTubeStreamResolver.bearerFor("7",now));
  assertFalse(MeeTubeStreamResolver.bearerFor("91",now));
  assertFalse(MeeTubeStreamResolver.bearerFor("92",now));
 }
 @Test public void oauthClientParse(){
  String html="x=aa;bb.clientIdName===1&&(x=cc);aa={clientId:\"id0\",zz:\"sec0\"};cc={clientId:\"id1\",zz:\"sec1\"}";
  String[] c=MeeTubeStreamResolver.oauthClientOf(html);
  assertNotNull(c);assertEquals("id0",c[0]);assertEquals("sec0",c[1]);
  String[] c1=MeeTubeStreamResolver.oauthClientOf(html,1);
  assertNotNull(c1);assertEquals("id1",c1[0]);assertEquals("sec1",c1[1]);
  assertNull(MeeTubeStreamResolver.oauthClientOf("<html></html>"));
 }

 @Test public void leanbackDataWrappedAndRefreshOnly(){
  long ends=System.currentTimeMillis()-1000;
  String cached="{\"data\":{\"a||a\":{\"accessToken\":\"velho\",\"accessTokenServerExpiration\":"+ends+",\"identity\":{\"ownerObfuscatedGaiaId\":\"a\"}}}}";
  String last="{\"data\":{\"ownerObfuscatedGaiaId\":\"a\",\"effectiveObfuscatedGaiaId\":\"a\",\"identityCredentials\":{\"refreshToken\":\"ref789\",\"clientIdName\":1}}}";
  assertTrue(MeeTubeStreamResolver.parseTokens(cached,last));
  assertFalse(MeeTubeStreamResolver.authenticated());
  assertTrue("refresh fura o freio (beta190)",MeeTubeStreamResolver.authAvailable());
  assertEquals(1,MeeTubeStreamResolver.authClientIdName());
  MeeTubeStreamResolver.setAuthToken("",0,"","");
  assertFalse(MeeTubeStreamResolver.authAvailable());
 }
 @Test public void refreshCaptureWakesWaitingTiles(){
  // Beta193: access vencido + refresh capturado acorda a
  // quadra em espera (resolve renova antes do freio).
  MeeTubeStreamResolver.setAuthToken("",0,"","");
  int[] fired={0};
  MeeTubeStreamResolver.setTokenCapturedListener(()->fired[0]++);
  long ends=System.currentTimeMillis()-1000;
  String cached="{\"data\":{\"a||a\":{\"accessToken\":\"velho\",\"accessTokenServerExpiration\":"+ends+",\"identity\":{\"ownerObfuscatedGaiaId\":\"a\"}}}}";
  String last="{\"data\":{\"ownerObfuscatedGaiaId\":\"a\",\"effectiveObfuscatedGaiaId\":\"a\",\"identityCredentials\":{\"refreshToken\":\"ref193\",\"clientIdName\":0}}}";
  assertTrue(MeeTubeStreamResolver.parseTokens(cached,last));
  assertEquals(1,fired[0]);
  // Captura repetida nao dispara de novo.
  assertTrue(MeeTubeStreamResolver.parseTokens(cached,last));
  assertEquals(1,fired[0]);
  MeeTubeStreamResolver.setTokenCapturedListener(null);
  MeeTubeStreamResolver.setAuthToken("",0,"","");
 }
 @Test public void oauthClientSecondOccurrence(){
  String html="q=zz;ww.clientIdName===1&&(q=yy);"
   +"x=aa;bb.clientIdName===1&&(x=cc);"
   +"aa={clientId:\"id0\",zz:\"sec0\"};"
   +"cc={clientId:\"id1\",zz:\"sec1\"}";
  String[] c=MeeTubeStreamResolver.oauthClientOf(html,0);
  assertNotNull(c);assertEquals("id0",c[0]);
 }
 @Test public void tvContextParse(){
  String html="{\"INNERTUBE_API_KEY\":\"chave123\","
   +"\"INNERTUBE_CONTEXT\":{\"client\":{\"clientName\":"
   +"\"TVHTML5\",\"clientVersion\":\"7.2026\","
   +"\"visitorData\":\"Cg123\"},\"request\":{}}}"
   +" resto } {";
  String[] tv=MeeTubeStreamResolver.parseTvContext(html);
  assertNotNull(tv);assertEquals("chave123",tv[1]);
  assertTrue(tv[0].contains("TVHTML5"));
  assertTrue(tv[0].endsWith("}}"));
  assertNull(MeeTubeStreamResolver.parseTvContext("<html>"));
 }
}
