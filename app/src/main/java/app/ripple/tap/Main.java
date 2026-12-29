package app.ripple.tap;

import android.app.*;
import android.os.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.*;
import android.hardware.*;
import android.provider.*;
import android.security.keystore.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.security.*;
import java.security.cert.X509Certificate;
import java.util.concurrent.*;
import javax.net.ssl.*;

public class Main extends Activity {
 static final int BLUE=0xff49fa87, INK=0xfff5fff7, BG=0xff030604;
 TextView title,note;
 Button send,receive;
 ProgressBar bar;
 Button pair;
 SensorManager sensors;
 volatile long touched=-10000;
 volatile DatagramSocket udp;
 volatile Socket socket;
 volatile ServerSocket listener;
 volatile boolean stopped;
 Uri file;
 int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 LinearLayout stack;
 <T extends View> T add(T v,int h,int gap){
  LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,h);
  p.topMargin=dp(gap); stack.addView(v,p);return v;
 }
 TextView label(String s,int size,int color,boolean bold){
  TextView v=add(new TextView(this),-2,14);
  v.setGravity(Gravity.CENTER);v.setText(s);v.setTextSize(size);v.setTextColor(color);
  if(bold)v.setTypeface(Typeface.DEFAULT_BOLD);
  return v;
 }
 Button button(String s,int bg,int fg){
  Button b=add(new Button(this),dp(56),12);
  GradientDrawable d=new GradientDrawable();d.setColor(bg);d.setCornerRadius(dp(19));
  b.setBackground(d);b.setTextColor(fg);b.setAllCaps(false);b.setText(s);b.setTextSize(17);
  return b;
 }
 public void onCreate(Bundle state){
  super.onCreate(state);
  getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
  getWindow().getDecorView().setSystemUiVisibility(0);
  ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(BG);scroll.setFillViewport(true);
  stack=new LinearLayout(this);stack.setOrientation(LinearLayout.VERTICAL);stack.setGravity(Gravity.CENTER);
  stack.setPadding(dp(26),dp(20),dp(26),dp(24));scroll.addView(stack);setContentView(scroll);
  label("R I P P L E",14,BLUE,true);
  add(new View(this){
   Paint p=new Paint(1);
   protected void onDraw(Canvas c){
    float x=getWidth()/2f,y=getHeight()/2f;
    for(int i=3;i>0;i--){
     p.setColor(0x193bff80);c.drawCircle(x,y,dp(44+18*i),p);
    }
    p.setShader(new LinearGradient(x,y-dp(44),x,y+dp(44),0xff8affad,0xff16cc60,Shader.TileMode.CLAMP));
    c.drawCircle(x,y,dp(44),p);p.setShader(null);p.setColor(BG);
    p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(dp(5));
    c.drawLine(x,y+dp(19),x,y-dp(18),p);
    for(int i:new int[]{-1,1})c.drawLine(x,y-dp(18),x+i*dp(16),y-dp(2),p);
   }
  },dp(205),12);
  title=label("Share nearby",31,INK,true);
  note=label("Connect both phones to the same Wi-Fi.\nChoose a file or get ready to receive.",16,0xffabc1b1,false);
  bar=add(new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal),dp(8),24);
  bar.setMax(1000);bar.setVisibility(View.INVISIBLE);
  send=button("Choose a file",BLUE,BG);
  receive=button("Receive",0xff14251a,BLUE);
  sensors=getSystemService(SensorManager.class);
  pair=button("Pair manually",BLUE,BG);
  pair.setVisibility(View.GONE);
  pair.setOnClickListener(v->trigger());
  bar.setProgressTintList(android.content.res.ColorStateList.valueOf(BLUE));
  send.setOnClickListener(v->{
   startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),1);
  });
  receive.setOnClickListener(v->{
   busy("Getting ready","Opening a private connection…");work(this::listen);
  });
 }
 void trigger(){
  touched=SystemClock.elapsedRealtime();
  title.setText("Looking nearby");
  note.setText("Waiting for the other phone…");
  pair.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
 }
 final SensorEventListener motion=new SensorEventListener(){
  float x,y,z; boolean first=true;
  public void onAccuracyChanged(Sensor s,int a){}
  public void onSensorChanged(SensorEvent e){
   float[] v=e.values;
   float dx=v[0]-x,dy=v[1]-y,dz=v[2]-z;
   x=v[0];y=v[1];z=v[2];
   if(!first && dx*dx+dy*dy+dz*dz>12 && !recent())trigger();
   first=false;
  }
 };
 boolean recent(){return SystemClock.elapsedRealtime()-touched<3000;}
 void arm(){
  runOnUiThread(()->{
   if(stopped)return;
   busy("Touch to pair","Gently touch the top edges together, or tap Pair manually on both screens.");
   pair.setVisibility(View.VISIBLE);
   Sensor sensor=sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
   if(sensor!=null)sensors.registerListener(motion,sensor,SensorManager.SENSOR_DELAY_GAME);
  });
 }
 void disarm(){
  sensors.unregisterListener(motion);pair.setVisibility(View.GONE);
 }
 void connected(){
  runOnUiThread(()->{disarm();busy("Connecting","You can move the phones apart.");});
 }
 static final int PORT=43862, MAGIC=0x52504c32;
 byte[] discover(InetAddress local,byte[] offer)throws Exception{
  boolean receiver=offer!=null;
  long until=SystemClock.elapsedRealtime()+120000;
  try(DatagramSocket d=new DatagramSocket(receiver?PORT:0)){
   udp=d;d.setBroadcast(true);d.setSoTimeout(180);
   InetAddress broadcast=InetAddress.getByName("255.255.255.255");
   NetworkInterface nic=NetworkInterface.getByInetAddress(local);
   if(nic!=null)for(InterfaceAddress ia:nic.getInterfaceAddresses())
    if(local.equals(ia.getAddress())&&ia.getBroadcast()!=null)broadcast=ia.getBroadcast();
   long nonce=new SecureRandom().nextLong();
   byte[] query=ByteBuffer.allocate(12).putInt(MAGIC).putLong(nonce).array();
   arm();
   while(!stopped&&SystemClock.elapsedRealtime()<until){
    if(!receiver&&recent())d.send(new DatagramPacket(query,12,broadcast,PORT));
    byte[] buf=new byte[128];DatagramPacket packet=new DatagramPacket(buf,buf.length);
    try{d.receive(packet);}catch(SocketTimeoutException ex){
     if(!recent()&&touched>0)runOnUiThread(()->{if(!recent()&&pair.isShown()){title.setText("Try again");note.setText("Tap Pair manually on both phones within 3 seconds.");}});
     continue;
    }
    if(!recent()||packet.getLength()!=(receiver?12:82))continue;
    ByteBuffer b=ByteBuffer.wrap(buf);if(b.getInt()!=MAGIC)continue;
    long id=b.getLong();
    if(receiver){
     byte[] response=ByteBuffer.allocate(82).putInt(MAGIC).putLong(id).put(offer).array();
     for(int i=0;i<3;i++)d.send(new DatagramPacket(response,82,packet.getSocketAddress()));
     connected();return null;
    }
    if(id==nonce){
     byte[] response=new byte[70];b.get(response);
     if(!java.util.Arrays.equals(packet.getAddress().getAddress(),java.util.Arrays.copyOf(response,4)))continue;
     connected();return response;
    }
   }
   throw new IOException("Pairing timed out. Check that Wi-Fi allows local discovery.");
  }
 }
 void busy(String t,String s){
  getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  title.setText(t);note.setText(s);send.setVisibility(View.GONE);
  receive.setText("Cancel");receive.setOnClickListener(v->reset());
 }
 void reset(){shutdown();recreate();}
 void shutdown(){
  stopped=true;disarm();if(udp!=null)udp.close();
  try{if(listener!=null)listener.close();}catch(Exception ignored){}
  try{if(socket!=null)socket.close();}catch(Exception ignored){}
 }
 protected void onStop(){super.onStop();if(send.getVisibility()==View.GONE)shutdown();}
 protected void onResume(){super.onResume();if(stopped)recreate();}
 interface Task{void run() throws Exception;}
 void work(Task task){
  new Thread(()->{
   try{task.run();}
   catch(Exception e){result("Transfer stopped",e.getMessage()==null?"Check both phones and try again.":e.getMessage());}
   finally{
    
    try{if(listener!=null)listener.close();}catch(Exception ignored){}
    try{if(socket!=null)socket.close();}catch(Exception ignored){}
   }
  }).start();
 }
 void result(String t,String s){
  runOnUiThread(()->{
   if(stopped)return;
   disarm();getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
   title.setText(t);note.setText(s);receive.setText("Done");bar.setVisibility(View.INVISIBLE);
  });
 }
 protected void onActivityResult(int request,int code,Intent data){
  super.onActivityResult(request,code,data);
  if(code!=RESULT_OK||data==null)return;
  file=data.getData();
  busy("Preparing","Checking Wi-Fi…");
  work(()->push(file,discover(wifi(),null)));
 }
 byte[] hash(X509Certificate cert)throws Exception{
  return MessageDigest.getInstance("SHA-256").digest(cert.getEncoded());
 }
 InetAddress wifi()throws IOException{
  ConnectivityManager cm=getSystemService(ConnectivityManager.class);
  Network net=cm.getActiveNetwork();NetworkCapabilities cap=cm.getNetworkCapabilities(net);
  LinkProperties lp=cm.getLinkProperties(net);
  if(cap!=null&&cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)&&lp!=null)
   for(LinkAddress a:lp.getLinkAddresses())if(a.getAddress() instanceof Inet4Address)return a.getAddress();
  throw new IOException("Connect to Wi-Fi with IPv4 and try again.");
 }
 int pairCode(byte[] offer)throws Exception{
  byte[] digest=MessageDigest.getInstance("SHA-256").digest(offer);
  return 100000+(ByteBuffer.wrap(digest).getInt()&0x7fffffff)%900000;
 }
 void listen()throws Exception{
  InetAddress ip=wifi();
  KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
  if(!ks.containsAlias("ripple")){
   KeyPairGenerator gen=KeyPairGenerator.getInstance("EC","AndroidKeyStore");
   gen.initialize(new KeyGenParameterSpec.Builder("ripple",KeyProperties.PURPOSE_SIGN|KeyProperties.PURPOSE_VERIFY)
    .setDigests("SHA-256","SHA-384","SHA-512").build());gen.generateKeyPair();
  }
  KeyManagerFactory km=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());km.init(ks,null);
  SSLContext ctx=SSLContext.getInstance("TLS");ctx.init(km.getKeyManagers(),null,null);
  byte[] secret=new byte[32];new SecureRandom().nextBytes(secret);
  listener=ctx.getServerSocketFactory().createServerSocket(0,1,ip);listener.setSoTimeout(120000);
  if(stopped)return;
  byte[] offer=ByteBuffer.allocate(70).put(ip.getAddress()).putShort((short)listener.getLocalPort())
   .put(hash((X509Certificate)ks.getCertificate("ripple"))).put(secret).array();
  discover(ip,offer);
  socket=listener.accept();listener.close();socket.setSoTimeout(75000);
  DataInputStream in=new DataInputStream(new BufferedInputStream(socket.getInputStream(),262144));
  byte[] proof=new byte[32];in.readFully(proof);
  if(!MessageDigest.isEqual(secret,proof))throw new IOException("Pairing failed.");
  int code=pairCode(offer);
  DataOutputStream verify=new DataOutputStream(socket.getOutputStream());
  verify.writeInt(MAGIC);verify.flush();
  runOnUiThread(()->busy(String.valueOf(code),"Check this code on the sending phone."));
  String name=in.readUTF().replaceAll("[^\\p{L}\\p{N} ._()-]","_").trim();
  long size=in.readLong();
  if(size<0||name.isEmpty()||name.startsWith(".")||name.length()>180)throw new IOException("Unsupported file name or size.");
  ArrayBlockingQueue<Boolean> answer=new ArrayBlockingQueue<>(1);
  runOnUiThread(()->{
   if(stopped)return;
   new AlertDialog.Builder(this).setTitle("Receive file?  "+code).setMessage(name+"\n"+android.text.format.Formatter.formatFileSize(this,size))
    .setPositiveButton("Accept",(d,w)->answer.offer(true)).setNegativeButton("Decline",(d,w)->answer.offer(false))
    .setOnCancelListener(d->answer.offer(false)).show();
  });
  OutputStream ack=socket.getOutputStream();
  if(!Boolean.TRUE.equals(answer.poll(60,TimeUnit.SECONDS))||stopped){ack.write(0);throw new IOException("Request declined or expired.");}
  ContentResolver cr=getContentResolver();ContentValues cv=new ContentValues();
  cv.put("_display_name",name);cv.put("is_pending",1);cv.put("relative_path","Download/Ripple/");
  Uri dest=cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,cv);
  if(dest==null)throw new IOException("Cannot create download.");
  boolean saved=false;
  try{
   try(OutputStream out=cr.openOutputStream(dest)){
    ack.write(1);ack.flush();copy(in,out,size,"Receiving");
   }
   cv.clear();cv.put("is_pending",0);
   if(cr.update(dest,cv,null,null)!=1)throw new IOException("Could not publish file.");
   saved=true;ack.write(2);ack.flush();result("Received","Saved in Downloads / Ripple");
  }finally{if(!saved)cr.delete(dest,null,null);}
 }
 void push(Uri uri,byte[] reply)throws Exception{
  ByteBuffer data=ByteBuffer.wrap(reply);
  byte[] host=new byte[4],pin=new byte[32],secret=new byte[32];data.get(host);
  int port=data.getShort()&65535;data.get(pin);data.get(secret);
  InetAddress peer=InetAddress.getByAddress(host);
  InetAddress local=wifi();
  if(!peer.isSiteLocalAddress())throw new IOException("Use a private Wi-Fi network.");
  SSLContext ctx=SSLContext.getInstance("TLS");
  ctx.init(null,new TrustManager[]{new X509TrustManager(){
   public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
   public void checkClientTrusted(X509Certificate[] chain,String auth)throws java.security.cert.CertificateException{
    throw new java.security.cert.CertificateException();
   }
   public void checkServerTrusted(X509Certificate[] chain,String auth)throws java.security.cert.CertificateException{
    try{if(MessageDigest.isEqual(pin,hash(chain[0])))return;}
    catch(Exception e){throw new java.security.cert.CertificateException(e);}
    throw new java.security.cert.CertificateException("Device mismatch");
   }
  }},null);
  SSLSocket tls=(SSLSocket)ctx.getSocketFactory().createSocket();socket=tls;
  if(stopped)return;
  tls.bind(new InetSocketAddress(local,0));tls.connect(new InetSocketAddress(peer,port),8000);
  tls.setSoTimeout(75000);tls.startHandshake();
  String name;long size;
  try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE},null,null,null)){
   if(c==null||!c.moveToFirst()||c.isNull(1))throw new IOException("Choose a local file with known size.");
   name=c.getString(0);size=c.getLong(1);
  }
  DataOutputStream out=new DataOutputStream(new BufferedOutputStream(tls.getOutputStream(),262144));
  out.write(secret);out.flush();
  if(new DataInputStream(tls.getInputStream()).readInt()!=MAGIC)throw new IOException("Unknown peer.");
  int code=pairCode(reply);
  ArrayBlockingQueue<Boolean> match=new ArrayBlockingQueue<>(1);
  runOnUiThread(()->{
   if(stopped)return;
   new AlertDialog.Builder(this).setTitle("Check code  "+code)
    .setMessage("Only send if the receiving phone shows this same code.")
    .setPositiveButton("Match & send",(d,w)->match.offer(true))
    .setNegativeButton("Cancel",(d,w)->match.offer(false))
    .setOnCancelListener(d->match.offer(false)).show();
  });
  if(!Boolean.TRUE.equals(match.poll(60,TimeUnit.SECONDS))||stopped)throw new IOException("Pairing cancelled.");
  out.writeUTF(name);out.writeLong(size);out.flush();
  runOnUiThread(()->busy("Waiting for approval",name));
  InputStream ack=tls.getInputStream();
  if(ack.read()!=1)throw new IOException("File was not accepted.");
  try(InputStream src=getContentResolver().openInputStream(uri)){copy(src,out,size,"Sending");out.flush();}
  if(ack.read()!=2)throw new IOException("Save was not confirmed.");
  result("Sent",name);
 }
 void copy(InputStream in,OutputStream out,long size,String action)throws IOException{
  byte[] buf=new byte[262144];long done=0,start=SystemClock.elapsedRealtime(),last=0;
  while(done<size){
   if(stopped)throw new IOException("Cancelled");
   int n=in.read(buf,0,(int)Math.min(size-done,buf.length));
   if(n<0)throw new EOFException("File ended early.");
   out.write(buf,0,n);done+=n;
   long now=SystemClock.elapsedRealtime();
   if(now-last>=150||done==size){
    last=now;int progress=(int)(1000.0*done/size);
    String speed=String.format(java.util.Locale.US,"%.1f MB/s",done/1000.0/Math.max(1,now-start));
    runOnUiThread(()->{title.setText(action+" "+progress/10+"%");note.setText(speed);bar.setVisibility(View.VISIBLE);bar.setProgress(progress);});
   }
  }
 }
}