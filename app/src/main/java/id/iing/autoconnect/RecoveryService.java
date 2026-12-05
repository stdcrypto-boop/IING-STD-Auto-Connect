package id.iing.autoconnect;
import android.app.*;import android.content.*;import android.net.*;import android.os.*;import org.json.*;import java.net.*;import java.io.*;import java.util.*;import java.util.concurrent.*;
public class RecoveryService extends Service {
 ScheduledExecutorService worker; PowerManager.WakeLock lock; BoltClient client; Transport transport; int failures; long next;
 public IBinder onBind(Intent i){return null;}
 public int onStartCommand(Intent i,int flags,int id){
 if(!getSharedPreferences("state",0).getBoolean("enabled",false)){stopSelf();return START_NOT_STICKY;}
 NotificationManager nm=getSystemService(NotificationManager.class); NotificationChannel ch=new NotificationChannel("recovery","Auto Connect",NotificationManager.IMPORTANCE_LOW);ch.setSound(null,null);nm.createNotificationChannel(ch);
 startForeground(1,new Notification.Builder(this,"recovery").setSmallIcon(android.R.drawable.stat_notify_sync).setContentTitle("IING-STD Auto Connect").setContentText("Pemantauan WIFI 2 STD aktif").setOngoing(true).setContentIntent(PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE)).build());
 if(worker==null){lock=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"iing:recovery");lock.acquire();transport=new Transport();client=new BoltClient(transport);worker=Executors.newSingleThreadScheduledExecutor();worker.scheduleWithFixedDelay(this::tick,0,10,TimeUnit.SECONDS);}return START_STICKY;}
 void report(String s){android.content.SharedPreferences p=getSharedPreferences("state",0);if(!s.equals(p.getString("status",""))){String h=new java.text.SimpleDateFormat("HH:mm:ss",Locale.US).format(new Date())+" "+s+"\n"+p.getString("history","");p.edit().putString("status",s).putString("history",h.substring(0,Math.min(4000,h.length()))).apply();}}
 void tick(){try{if(SystemClock.elapsedRealtime()<next)return;String pw=Vault.load(this);BoltClient.Status s=client.status(pw);switch(s.link){case CONNECTED:failures=0;report("Terhubung ke 05052005");break;case CONNECTING:report("Sedang menyambungkan");break;case DISCONNECTED:if(s.explicitlyDisconnected()&&s.receiverReady()){BoltClient.Attempt a=client.connect(pw);report(a.message);next=SystemClock.elapsedRealtime()+30000;}else report("Receiver belum siap");break;default:report("Status belum terbaca");}}catch(Exception e){report("Akses Bolt gagal; mencoba kembali");next=SystemClock.elapsedRealtime()+Math.min(120000,10000L*(++failures));}}
 public void onDestroy(){if(worker!=null)worker.shutdownNow();if(lock!=null&&lock.isHeld())lock.release();super.onDestroy();}
 class Transport implements BoltClient.Api{
 CookieManager cookies=new CookieManager(null,CookiePolicy.ACCEPT_ALL);Network previous;
 public void clearSession(){cookies.getCookieStore().removeAll();}
 public JSONObject request(String path,Map<String,String> body)throws Exception{
 ConnectivityManager cm=getSystemService(ConnectivityManager.class);Network chosen=null;
 for(Network n:cm.getAllNetworks()){NetworkCapabilities c=cm.getNetworkCapabilities(n);LinkProperties lp=cm.getLinkProperties(n);if(c==null||lp==null||!c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))continue;for(RouteInfo route:lp.getRoutes())if(route.getGateway()!=null&&"192.168.0.1".equals(route.getGateway().getHostAddress()))chosen=n;}
 if(chosen==null)throw new IOException("Hubungkan WIFI 2 STD");if(!chosen.equals(previous)){clearSession();previous=chosen;}
 URL u=new URL("http://192.168.0.1"+path);HttpURLConnection c=(HttpURLConnection)chosen.openConnection(u,java.net.Proxy.NO_PROXY);try{c.setConnectTimeout(4000);c.setReadTimeout(6000);c.setInstanceFollowRedirects(false);c.setRequestProperty("Referer","http://192.168.0.1/index.html");for(Map.Entry<String,List<String>> e:cookies.get(u.toURI(),Collections.emptyMap()).entrySet())for(String v:e.getValue())c.addRequestProperty(e.getKey(),v);
 if(body!=null){c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/x-www-form-urlencoded");StringBuilder b=new StringBuilder();for(Map.Entry<String,String> e:body.entrySet()){if(b.length()>0)b.append('&');b.append(BoltClient.encode(e.getKey())).append('=').append(BoltClient.encode(e.getValue()));}byte[] bytes=b.toString().getBytes("UTF-8");c.setFixedLengthStreamingMode(bytes.length);try(OutputStream o=c.getOutputStream()){o.write(bytes);}}
 cookies.put(u.toURI(),c.getHeaderFields());try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1){out.write(buf,0,n);if(out.size()>262144)throw new IOException("Response too large");}return new JSONObject(out.toString("UTF-8"));}}finally{c.disconnect();}
 }}
}