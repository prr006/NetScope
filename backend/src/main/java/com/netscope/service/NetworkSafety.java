package com.netscope.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.net.*;

@Component
public class NetworkSafety {
 @Value("${netscope.security.allow-private-addresses:false}") private boolean allowPrivate;
 public URI validateUrl(String raw){
  try{
   URI uri=URI.create(raw.trim()).normalize();
   String scheme=uri.getScheme();
   if(!uri.isAbsolute()||(!"http".equalsIgnoreCase(scheme)&&!"https".equalsIgnoreCase(scheme))||uri.getHost()==null||uri.getUserInfo()!=null||uri.getFragment()!=null) throw new IllegalArgumentException();
   validateHost(uri.getHost()); return uri;
  }catch(Exception e){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"URL must be a valid HTTP or HTTPS address with a public destination and no embedded credentials");}
 }
 public void validateHost(String host){ resolveAddresses(host); }
 public InetAddress[] resolveAddresses(String rawHost){
  String host=rawHost!=null&&rawHost.startsWith("[")&&rawHost.endsWith("]")?rawHost.substring(1,rawHost.length()-1):rawHost;
  try{
   if(!allowPrivate&&(host.equalsIgnoreCase("localhost")||host.endsWith(".localhost")||host.endsWith(".local")))throw new IllegalArgumentException();
   InetAddress[] addresses=InetAddress.getAllByName(host);
   if(addresses.length==0)throw new IllegalArgumentException();
   if(!allowPrivate)for(InetAddress address:addresses){
    if(address.isAnyLocalAddress()||address.isLoopbackAddress()||address.isLinkLocalAddress()||address.isSiteLocalAddress()||address.isMulticastAddress())throw new IllegalArgumentException();
    byte[] b=address.getAddress();
    if(b.length==4){int a=b[0]&255,c=b[1]&255,d=b[2]&255;if(a==0||a==10||a==127||a>=224||(a==169&&c==254)||(a==172&&c>=16&&c<=31)||(a==192&&(c==168||(c==0&&d==0)||(c==0&&d==2)||(c==88&&d==99)||(c==0&&d==0)))||(a==100&&c>=64&&c<=127)||(a==198&&(c==18||c==19||c==51&&d==100))||(a==203&&c==0&&d==113))throw new IllegalArgumentException();}
    if(b.length==16&&((b[0]&0xfe)==0xfc||(b[0]&255)==0x20&&(b[1]&255)==0x01&&(b[2]&255)==0x0d&&(b[3]&255)==0xb8))throw new IllegalArgumentException();
   }
   return addresses;
  }catch(Exception e){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Destination is not permitted by the network safety policy");}
 }
}
