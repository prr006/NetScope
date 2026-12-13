package com.netscope.monitoring;

import org.springframework.stereotype.Component;
import javax.net.ssl.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** HTTP/1.1 probe pinned to a previously validated address (no second DNS lookup). */
@Component
public class PinnedHttpChecker {
 private static final ScheduledExecutorService DEADLINES=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"netscope-http-deadline");t.setDaemon(true);return t;});
 public int check(URI uri,InetAddress address,String method,int connectTimeoutMs,int requestTimeoutMs)throws IOException{
  int port=uri.getPort()>0?uri.getPort():"https".equalsIgnoreCase(uri.getScheme())?443:80;
  Socket raw=new Socket();raw.connect(new InetSocketAddress(address,port),connectTimeoutMs);raw.setSoTimeout(requestTimeoutMs);
  AtomicBoolean timedOut=new AtomicBoolean();ScheduledFuture<?> deadline=DEADLINES.schedule(()->{timedOut.set(true);try{raw.close();}catch(IOException ignored){}},requestTimeoutMs,TimeUnit.MILLISECONDS);
  try(Socket socket=wrapTlsIfRequired(raw,uri,port,requestTimeoutMs)){
   String host=bareHost(uri.getHost());String authority=(host.contains(":")?"["+host+"]":host)+(uri.getPort()>0?":"+uri.getPort():"");
   String path=uri.getRawPath()==null||uri.getRawPath().isEmpty()?"/":uri.getRawPath();if(uri.getRawQuery()!=null)path+="?"+uri.getRawQuery();
   OutputStream out=socket.getOutputStream();out.write((method+" "+path+" HTTP/1.1\r\nHost: "+authority+"\r\nUser-Agent: NetScope-Monitor/1.0\r\nAccept: */*\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));out.flush();
   BufferedInputStream in=new BufferedInputStream(socket.getInputStream());String statusLine=line(in,8192);
   if(statusLine==null||!statusLine.matches("HTTP/1\\.[01] [1-5][0-9]{2}( .*)?"))throw new IOException("Invalid HTTP response");
   int status=Integer.parseInt(statusLine.substring(9,12));int bytes=0;boolean complete=false;
   for(int i=0;i<64;i++){String header=line(in,8192);if(header==null)throw new IOException("Incomplete HTTP headers");bytes+=header.length();if(bytes>32768)throw new IOException("HTTP headers too large");if(header.isEmpty()){complete=true;break;}}
   if(!complete)throw new IOException("HTTP response contains too many headers");
   return status;
  }catch(IOException ex){if(timedOut.get()){SocketTimeoutException timeout=new SocketTimeoutException("HTTP request timed out");timeout.initCause(ex);throw timeout;}throw ex;}
  finally{deadline.cancel(false);}
 }
 private Socket wrapTlsIfRequired(Socket socket,URI uri,int port,int timeout)throws IOException{
  if(!"https".equalsIgnoreCase(uri.getScheme()))return socket;
  String host=bareHost(uri.getHost());SSLSocket ssl=(SSLSocket)((SSLSocketFactory)SSLSocketFactory.getDefault()).createSocket(socket,host,port,true);ssl.setSoTimeout(timeout);
  try{SSLParameters parameters=ssl.getSSLParameters();parameters.setEndpointIdentificationAlgorithm("HTTPS");if(!isIp(host))try{parameters.setServerNames(List.of(new SNIHostName(host)));}catch(IllegalArgumentException ignored){}ssl.setSSLParameters(parameters);ssl.startHandshake();return ssl;}
  catch(IOException|RuntimeException ex){try{ssl.close();}catch(IOException ignored){}throw ex;}
 }
 private String bareHost(String host){return host!=null&&host.startsWith("[")&&host.endsWith("]")?host.substring(1,host.length()-1):host;}
 private boolean isIp(String host){return host.contains(":")||host.matches("[0-9.]+");}
 private String line(InputStream in,int max)throws IOException{ByteArrayOutputStream out=new ByteArrayOutputStream();int c;while((c=in.read())!=-1){if(c=='\n')break;if(c!='\r'){if(out.size()>=max)throw new IOException("HTTP line too large");out.write(c);}}if(c==-1&&out.size()==0)return null;return out.toString(StandardCharsets.ISO_8859_1);}
}
