package com.mobipc.connect;
import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.*;
import android.hardware.display.*;
import android.media.*;
import android.media.projection.*;
import android.os.*;
import android.util.*;
import android.view.WindowManager;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
public class CaptureService extends Service {
 static volatile boolean running,ready; static volatile int maxSide=1280; MediaProjection projection; VirtualDisplay display; ImageReader reader; HandlerThread thread; int width,height,density; long lastFrame;boolean stopped;
 static void setMaxSide(int value){maxSide=(value==1920)?1920:1280;}
 @Override public IBinder onBind(Intent i){return null;}
 @Override public int onStartCommand(Intent i,int flags,int id){
  if(i==null||"STOP".equals(i.getAction())){stopSelf();return START_NOT_STICKY;}if(running)return START_NOT_STICKY;
  NotificationManager nm=getSystemService(NotificationManager.class);nm.createNotificationChannel(new NotificationChannel("share","MobiPC screen sharing",NotificationManager.IMPORTANCE_LOW));
  PendingIntent pi=PendingIntent.getService(this,1,new Intent(this,CaptureService.class).setAction("STOP"),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  Notification n=new Notification.Builder(this,"share").setContentTitle("MobiPC screen sharing active").setContentText("Tap Stop to end sharing and control").setSmallIcon(android.R.drawable.ic_menu_view).setOngoing(true).addAction(new Notification.Action.Builder(null,"Stop",pi).build()).build();
  try{
   startForeground(1,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
   Intent data=i.getParcelableExtra("data",Intent.class);if(data==null)throw new IllegalStateException();
   projection=((MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE)).getMediaProjection(i.getIntExtra("result",0),data);if(projection==null)throw new IllegalStateException();
   DisplayMetrics m=new DisplayMetrics();((WindowManager)getSystemService(WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(m);width=m.widthPixels;height=m.heightPixels;density=m.densityDpi;
   thread=new HandlerThread("screen-capture");thread.start();Handler h=new Handler(thread.getLooper());
   projection.registerCallback(new MediaProjection.Callback(){@Override public void onStop(){stopSelf();}@Override public void onCapturedContentResize(int w,int h){resizeCapture(w,h);}},h);
   reader=ImageReader.newInstance(width,height,PixelFormat.RGBA_8888,2);reader.setOnImageAvailableListener(this::capture,h);
   display=projection.createVirtualDisplay("MobiPC",width,height,density,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,h);
   if(display==null)throw new IllegalStateException("Android did not create the screen capture display.");
   ready=true;running=true;MainActivity.started();
  }catch(Exception e){running=false;ready=false;MainActivity.captureFailed(e.getMessage());stopSelf();}return START_NOT_STICKY;
 }
 void resizeCapture(int w,int h){
  if(w<=0||h<=0||!running||thread==null)return;
  Handler handler=new Handler(thread.getLooper());
  try{DisplayMetrics metrics=new DisplayMetrics();((WindowManager)getSystemService(WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(metrics);if(width==w&&height==h&&reader!=null)return;
   ImageReader old=reader;width=w;height=h;density=metrics.densityDpi;reader=ImageReader.newInstance(width,height,PixelFormat.RGBA_8888,2);reader.setOnImageAvailableListener(this::capture,handler);
   if(display!=null){display.resize(width,height,density);display.setSurface(reader.getSurface());}if(old!=null)old.close();ready=true;
  }catch(Exception e){MainActivity.captureFailed("Screen capture could not resize after the display changed.");stopSelf();}
 }
 void capture(ImageReader r){Image image=null;Bitmap scaled=null,paddedBitmap=null;try{
  image=r.acquireLatestImage();if(image==null||!running||!ready||System.currentTimeMillis()-lastFrame<83)return;lastFrame=System.currentTimeMillis();
  int frameWidth=image.getWidth(),frameHeight=image.getHeight();if(frameWidth<=0||frameHeight<=0)return;
  Image.Plane p=image.getPlanes()[0];ByteBuffer b=p.getBuffer();int ps=p.getPixelStride(), padded=frameWidth+(p.getRowStride()-ps*frameWidth)/ps;
  paddedBitmap=Bitmap.createBitmap(padded,frameHeight,Bitmap.Config.ARGB_8888);paddedBitmap.copyPixelsFromBuffer(b);
  float f=Math.min(1f,(float)maxSide/Math.max(frameWidth,frameHeight));int outW=Math.max(1,Math.round(frameWidth*f)),outH=Math.max(1,Math.round(frameHeight*f));
  scaled=Bitmap.createBitmap(outW,outH,Bitmap.Config.ARGB_8888);
  new Canvas(scaled).drawBitmap(paddedBitmap,new Rect(0,0,frameWidth,frameHeight),new Rect(0,0,outW,outH),new Paint(Paint.FILTER_BITMAP_FLAG));
  ByteArrayOutputStream out=new ByteArrayOutputStream();scaled.compress(Bitmap.CompressFormat.JPEG,75,out);MainActivity.frame(Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP));
 }catch(Exception ignored){}finally{if(image!=null)image.close();if(scaled!=null)scaled.recycle();if(paddedBitmap!=null)paddedBitmap.recycle();}}
 @Override public void onDestroy(){if(!stopped){stopped=true;running=false;ready=false;if(display!=null)display.release();if(reader!=null)reader.close();if(projection!=null)projection.stop();if(thread!=null)thread.quitSafely();MainActivity.stopped();}super.onDestroy();}
}
