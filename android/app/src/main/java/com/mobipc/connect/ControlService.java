package com.mobipc.connect;
import android.accessibilityservice.*;
import android.graphics.Path;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import org.json.JSONObject;
public class ControlService extends AccessibilityService {
 static volatile ControlService instance; double x=.5,y=.5,sx,sy;boolean down;
 @Override protected void onServiceConnected(){instance=this;}
 @Override public void onAccessibilityEvent(AccessibilityEvent e){}
 @Override public void onInterrupt(){down=false;}
 @Override public void onDestroy(){instance=null;down=false;MainActivity a=MainActivity.current.get();if(a!=null)a.runOnUiThread(()->{a.control=false;a.allowVoiceSites=false;a.updateStatus();a.evaluate("window.mobipcNativeControlLost&&window.mobipcNativeControlLost()");});super.onDestroy();}
 void gesture(double x1,double y1,double x2,double y2,long ms){DisplayMetrics m=new DisplayMetrics();((WindowManager)getSystemService(WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(m);Path p=new Path();p.moveTo((float)(x1*(m.widthPixels-1)),(float)(y1*(m.heightPixels-1)));p.lineTo((float)(x2*(m.widthPixels-1)),(float)(y2*(m.heightPixels-1)));dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p,0,ms)).build(),null,null);}
 void command(JSONObject o){String t=o.optString("t");if(o.has("x")&&o.has("y")){double a=o.optDouble("x",-1),b=o.optDouble("y",-1);if(!Double.isFinite(a)||!Double.isFinite(b)||a<0||a>1||b<0||b>1)return;x=a;y=b;}
  if(t.equals("click")&&o.optInt("b",-1)==0)gesture(x,y,x,y,70);
  else if(t.equals("down")&&o.optInt("b",-1)==0){sx=x;sy=y;down=true;}
  else if(t.equals("up")&&o.optInt("b",-1)==0&&down){down=false;gesture(sx,sy,x,y,250);}
  else if(t.equals("wheel")){double d=o.optDouble("dy",0);if(Double.isFinite(d)&&Math.abs(d)<=10000&&d!=0)gesture(x,y,x,Math.max(.05,Math.min(.95,y-Math.copySign(.3,d))),250);}
  else if(t.equals("key")&&!o.optBoolean("c")&&!o.optBoolean("a")&&!o.optBoolean("m")&&!o.optBoolean("s")){
   switch(o.optString("k")){case "Escape":performGlobalAction(GLOBAL_ACTION_BACK);break;case "AndroidHome":performGlobalAction(GLOBAL_ACTION_HOME);break;case "AndroidRecents":performGlobalAction(GLOBAL_ACTION_RECENTS);break;case "AndroidNotifications":performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS);break;}
  }
 }
}
