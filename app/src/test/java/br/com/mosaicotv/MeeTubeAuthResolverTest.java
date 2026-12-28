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
  MeeTubeStreamResolver.setAuthCookie(c);assertTrue(MeeTubeStreamResolver.authenticated());
  MeeTubeStreamResolver.setAuthCookie("");assertFalse(MeeTubeStreamResolver.authenticated());
 }
}
