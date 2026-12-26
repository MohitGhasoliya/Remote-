package com.mobipc.connect;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.ContentValues;
import android.graphics.BitmapFactory;
import android.content.pm.PackageManager;
import android.media.projection.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.provider.MediaStore;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;
import java.io.OutputStream;
import android.view.ViewGroup;
import android.speech.*;
import java.util.Locale;
import android.webkit.*;
import android.widget.*;
import androidx.webkit.*;
import org.json.JSONObject;
import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

public class MainActivity extends Activity {
 static final String ORIGIN="https://mohitghasoliya.github.io",URL=ORIGIN+"/Remote-/";
 static WeakReference<MainActivity> current=new WeakReference<>(null);
 WebView web; TextView status; boolean session,control,allowVoiceSites; PermissionRequest pendingWebPermission; final AtomicBoolean framePending=new AtomicBoolean(false); final AtomicLong frameSequence=new AtomicLong(0); final Handler mainHandler=new Handler(Looper.getMainLooper());
 ValueCallback<Uri[]> fileChooser; SpeechRecognizer recognizer; boolean voiceRequested; String voiceLanguage="en-US"; OnBackInvokedCallback backCallback;
 @Override public void onCreate(Bundle state){super.onCreate(state);current=new WeakReference<>(this);
  if(Build.VERSION.SDK_INT>=33){backCallback=this::handleSystemBack;getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT,backCallback);}
  LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
  status=new TextView(this);status.setText("Screen sharing off • control off");root.addView(status);
  LinearLayout bar=new LinearLayout(this);
  Button start=new Button(this);start.setText("Share");start.setOnClickListener(v->startScreenCapture());
  Button stop=new Button(this);stop.setText("STOP");stop.setOnClickListener(v->stopCapture());
  Button settings=new Button(this);settings.setText("Control");settings.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Optional remote control")
    .setMessage("Enable MobiPC under downloaded accessibility apps only if you trust this app. If Android says Restricted settings, open App info, use the top-right menu and choose Allow restricted settings if offered. Then return to Accessibility. Approve control separately for every session and disable it when finished.")
    .setNegativeButton("Cancel",null).setNeutralButton("App info",(d,w)->startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())))).setPositiveButton("Accessibility",(d,w)->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))).show());
  Button permissions=new Button(this);permissions.setText("Permissions");permissions.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("MobiPC permissions").setMessage("Camera and microphone can be managed in App info. Screen sharing and remote control still require approval for each session.").setNegativeButton("Close",null).setPositiveButton("App info",(d,w)->startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())))).show());
  for(Button button:new Button[]{start,stop,settings,permissions}){button.setTextSize(12);bar.addView(button,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1));}root.addView(bar);
  web=new WebView(this);web.getSettings().setJavaScriptEnabled(true);web.getSettings().setDomStorageEnabled(true);
  web.getSettings().setAllowFileAccess(false);web.getSettings().setAllowContentAccess(false);
  if(!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER))status.setText("Update Android System WebView; secure bridge unsupported.");
  else WebViewCompat.addWebMessageListener(web,"MobiNative",Collections.singleton(ORIGIN),(view,message,origin,isMainFrame,reply)->{
   if(!isMainFrame || !ORIGIN.equals(origin.toString()) || message.getData()==null)return;String payload=message.getData();if(payload.length()>18000000)return;
   if(payload.length()>4096){try{if(!"saveScreenshot".equals(new JSONObject(payload).optString("t")))return;}catch(Exception e){return;}}onBridge(payload);
  });
  web.setWebChromeClient(new WebChromeClient(){
   @Override public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, WebChromeClient.FileChooserParams params){
    if(fileChooser!=null)fileChooser.onReceiveValue(null);fileChooser=callback;
    try{Intent intent=new Intent(Intent.ACTION_GET_CONTENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("text/plain");startActivityForResult(Intent.createChooser(intent,"Choose token file"),44);return true;}
    catch(Exception e){fileChooser=null;callback.onReceiveValue(null);toast("No file picker available.");return true;}
   }
   @Override public void onPermissionRequest(PermissionRequest request){runOnUiThread(()->requestWebPermission(request));}
   @Override public void onPermissionRequestCanceled(PermissionRequest request){if(pendingWebPermission==request)pendingWebPermission=null;}
  });
  web.setWebViewClient(new WebViewClient(){
   @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){Uri u=r.getUrl();return !("https".equals(u.getScheme())&&"mohitghasoliya.github.io".equals(u.getHost())&&u.getPath()!=null&&u.getPath().startsWith("/Remote-/"));}
   @Override public void onPageStarted(WebView v,String u,android.graphics.Bitmap b){if(CaptureService.running)stopCapture();}
  });
  web.setDownloadListener((url,userAgent,contentDisposition,mimeType,contentLength)->{
   Uri u=Uri.parse(url);if(!"https".equals(u.getScheme())||!"mohitghasoliya.github.io".equals(u.getHost())||u.getPath()==null||!u.getPath().startsWith("/Remote-/")){toast("Download blocked: untrusted address.");return;}
   try{String name=URLUtil.guessFileName(url,contentDisposition,mimeType);DownloadManager.Request req=new DownloadManager.Request(u).setTitle(name).setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED).setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,name);((DownloadManager)getSystemService(DOWNLOAD_SERVICE)).enqueue(req);toast("Download started. Check Downloads.");}catch(Exception e){toast("Download could not start. Open the site in your browser.");}
  });
  root.addView(web,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,0,1));setContentView(root);web.loadUrl(URL);
 }
 void startScreenCapture(){
  if(CaptureService.running)return;
  new AlertDialog.Builder(this).setTitle("Share your screen?")
   .setMessage("An approved viewer can see your screen. Select the entire screen in the Android prompt. Stop from this app or its notification. Never share passwords or banking screens.")
   .setNegativeButton("Cancel",(d,w)->evaluate("window.mobipcNativeCaptureDenied&&window.mobipcNativeCaptureDenied()"))
   .setOnCancelListener(d->evaluate("window.mobipcNativeCaptureDenied&&window.mobipcNativeCaptureDenied()"))
   .setPositiveButton("Continue",(d,w)->{
    if(checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},41);return;}
    launchCapturePrompt();
   }).show();
 }
 void launchCapturePrompt(){MediaProjectionManager m=(MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE);
  startActivityForResult(Build.VERSION.SDK_INT>=34?m.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay()):m.createScreenCaptureIntent(),40);
 }
 void requestWebPermission(PermissionRequest request){
  if(pendingWebPermission!=null||!ORIGIN.equals(request.getOrigin().toString())){request.deny();return;}
  ArrayList<String> names=new ArrayList<>();
  for(String r:request.getResources()){
   if(PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r))names.add("microphone");
   else if(PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(r))names.add("camera");
   else {request.deny();return;}
  }
  if(names.isEmpty()){request.deny();return;}pendingWebPermission=request;
  boolean previouslyAllowed=true;for(String r:request.getResources()){
   String perm=PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r)?Manifest.permission.RECORD_AUDIO:Manifest.permission.CAMERA;
   if(checkSelfPermission(perm)!=PackageManager.PERMISSION_GRANTED||!getPreferences(MODE_PRIVATE).getBoolean("web-consent-"+r,false))previouslyAllowed=false;
  }
  if(previouslyAllowed){grantWebPermission();return;}
  new AlertDialog.Builder(this).setTitle("Allow "+android.text.TextUtils.join(" and ",names)+"?")
   .setMessage("MobiPC requests this only for the feature you selected. Android may ask for permission next.")
   .setNegativeButton("Deny",(d,w)->denyWebPermission()).setOnCancelListener(d->denyWebPermission())
   .setPositiveButton("Continue",(d,w)->{
    if(pendingWebPermission!=request)return;ArrayList<String> needed=new ArrayList<>();
    for(String r:request.getResources()){
     String permission=PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r)?Manifest.permission.RECORD_AUDIO:Manifest.permission.CAMERA;
     if(checkSelfPermission(permission)!=PackageManager.PERMISSION_GRANTED)needed.add(permission);
    }
    if(needed.isEmpty())grantWebPermission();else requestPermissions(needed.toArray(new String[0]),42);
   }).show();
 }
 void denyWebPermission(){if(pendingWebPermission!=null){pendingWebPermission.deny();pendingWebPermission=null;}}
 void grantWebPermission(){if(pendingWebPermission!=null){PermissionRequest p=pendingWebPermission;pendingWebPermission=null;android.content.SharedPreferences.Editor e=getPreferences(MODE_PRIVATE).edit();for(String r:p.getResources())e.putBoolean("web-consent-"+r,true);e.apply();p.grant(p.getResources());}}
 @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){super.onRequestPermissionsResult(code,permissions,results);
  boolean granted=results.length>0;for(int r:results)if(r!=PackageManager.PERMISSION_GRANTED)granted=false;
  if(code==41){if(granted)launchCapturePrompt();else{toast("Notifications are needed for the visible sharing status. Enable them in app settings and retry.");evaluate("window.mobipcNativeCaptureDenied&&window.mobipcNativeCaptureDenied()");}}
  else if(code==42){if(granted)grantWebPermission();else{denyWebPermission();toast("Permission denied. You can change it in Android app settings.");}}
  else if(code==43&&voiceRequested){if(granted)beginVoice();else{voiceRequested=false;voiceEvent("error","Microphone permission denied. Enable it in Android app settings.");}}
 }
 @Override public void onBackPressed(){handleSystemBack();}
 void handleSystemBack(){
  if(web==null){if(CaptureService.running)moveTaskToBack(true);else finish();return;}
  web.evaluateJavascript("Boolean(window.mobipcHandleAndroidBack&&window.mobipcHandleAndroidBack())",value->{
   if(!"true".equals(value)){
    String message=CaptureService.running?"Keep MobiPC in the background to continue the visible screen share, or stop sharing before you exit.":"Keep MobiPC open in the background, or confirm to close it.";
    new AlertDialog.Builder(this).setTitle("Leave MobiPC?").setMessage(message).setNegativeButton("Stay",null).setNeutralButton("Keep in background",(d,w)->moveTaskToBack(true)).setPositiveButton(CaptureService.running?"Stop & exit":"Exit",(d,w)->{stopCapture();finish();}).show();
   }
  });
 }
 @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==44){if(fileChooser!=null){ValueCallback<Uri[]> cb=fileChooser;fileChooser=null;cb.onReceiveValue(result==RESULT_OK&&data!=null&&data.getData()!=null?new Uri[]{data.getData()}:null);}return;}if(request==40){if(result==RESULT_OK&&data!=null){try{Intent i=new Intent(this,CaptureService.class);i.putExtra("result",result);i.putExtra("data",data);startForegroundService(i);}catch(Exception e){captureFailed("Android could not start the visible capture service. Check notifications and try again.");}}else evaluate("window.mobipcNativeCaptureDenied&&window.mobipcNativeCaptureDenied()");}}
 void onBridge(String raw){try{JSONObject m=new JSONObject(raw);String t=m.optString("t");
  if(t.equals("startVoice")){startVoice(m.optString("language","en-US"));}
  else if(t.equals("stopVoice")){stopVoice();}
  else if(t.equals("downloadImage")){requestImageDownload(m.optString("url",""));}
  else if(t.equals("saveScreenshot")){saveScreenshot(m.optString("data",""));}
  else if(t.equals("openCommonsSource")){openCommonsSource(m.optString("url",""));}
  else if(t.equals("openImageSearch")){openImageSearch(m.optString("url",""));}
  else if(t.equals("captureProfile")){CaptureService.setMaxSide(m.optInt("max",1280));}
  else if(t.equals("startCapture")){CaptureService.setMaxSide(m.optInt("max",1280));startScreenCapture();}
  else if(t.equals("session")){session=m.optBoolean("on",false);if(!session){control=false;allowVoiceSites=false;if(ControlService.instance!=null)ControlService.instance.down=false;updateStatus();}}
  else if(t.equals("controlOff")){control=false;allowVoiceSites=false;if(ControlService.instance!=null)ControlService.instance.down=false;updateStatus();}
  else if(t.equals("stopCapture")){stopCapture();}
  else if(t.equals("requestControl")){
   if(!session||!CaptureService.ready||ControlService.instance==null){toast("Start entire-screen sharing, approve the connection, and enable accessibility first.");return;}
   new AlertDialog.Builder(this).setTitle("Allow this viewer to control your phone?")
    .setMessage("The viewer can tap, swipe, go back, go home, open recent apps and notifications while this session is active. Do not open passwords, banking or private screens. Stop at any time.")
    .setNegativeButton("Deny",null).setPositiveButton("Allow for this session",(d,w)->{if(session&&CaptureService.ready&&ControlService.instance!=null){control=true;updateStatus();evaluate("window.mobipcNativeControlGranted&&window.mobipcNativeControlGranted()");}}).show();
  }else if(t.equals("command")&&session&&control&&CaptureService.ready&&ControlService.instance!=null){JSONObject c=m.optJSONObject("command");if(c!=null){if("openUrl".equals(c.optString("t")))requestRemoteVoiceUrl(c.optString("url",""));else ControlService.instance.command(c);}}
 }catch(Exception ignored){}}

 void openImageSearch(String raw){
  try{Uri u=Uri.parse(raw);if(!"https".equals(u.getScheme())||!"www.google.com".equals(u.getHost())||!"/search".equals(u.getPath())||!"isch".equals(u.getQueryParameter("tbm"))||raw.length()>2048){toast("Invalid Google Images search.");return;}
   LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);LinearLayout nav=new LinearLayout(this);
   WebView browser=new WebView(this);browser.getSettings().setJavaScriptEnabled(true);browser.getSettings().setDomStorageEnabled(true);browser.getSettings().setAllowFileAccess(false);browser.getSettings().setAllowContentAccess(false);browser.getSettings().setJavaScriptCanOpenWindowsAutomatically(false);browser.setWebViewClient(new WebViewClient(){@Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return !"https".equalsIgnoreCase(r.getUrl().getScheme());}});browser.setWebChromeClient(new WebChromeClient());
   Button back=new Button(this);back.setText("Back");back.setOnClickListener(v->{if(browser.canGoBack())browser.goBack();});nav.addView(back);
   Button close=new Button(this);close.setText("Close");nav.addView(close);box.addView(nav);box.addView(browser,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,0,1));
   AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Google Images").setView(box).create();close.setOnClickListener(v->dialog.dismiss());dialog.setOnDismissListener(d->{browser.stopLoading();browser.destroy();});dialog.show();dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT);browser.loadUrl(u.toString());
  }catch(Exception e){toast("Could not open image search.");}
 }
 void openCommonsSource(String raw){
  try{Uri u=Uri.parse(raw);if(!"https".equals(u.getScheme())||!"commons.wikimedia.org".equals(u.getHost())||u.getUserInfo()!=null||u.getPort()!=-1||u.getPath()==null||!u.getPath().startsWith("/wiki/File:")){toast("Only Wikimedia Commons image-source pages can open here.");return;}
   new AlertDialog.Builder(this).setTitle("Open image source?").setMessage("View the Wikimedia Commons source and licence in your browser?").setNegativeButton("Cancel",null).setPositiveButton("Open source",(d,w)->{try{startActivity(new Intent(Intent.ACTION_VIEW,u));}catch(Exception e){toast("No browser is available to open the source.");}}).show();
  }catch(Exception e){toast("That image source link is not valid.");}
 }
 void saveScreenshot(String encoded){
  if(encoded==null||encoded.length()<32||encoded.length()>18000000){evaluate("window.mobipcNativeScreenshotSaved&&window.mobipcNativeScreenshotSaved(false,'Screenshot file is too large or invalid.')");return;}
  runOnUiThread(()->new AlertDialog.Builder(this).setTitle("Save this screenshot?").setMessage("Save the screenshot and your local marks to Pictures/MobiPC on this phone?").setNegativeButton("Cancel",(d,w)->evaluate("window.mobipcNativeScreenshotSaved&&window.mobipcNativeScreenshotSaved(false,'Save cancelled.')")).setOnCancelListener(d->evaluate("window.mobipcNativeScreenshotSaved&&window.mobipcNativeScreenshotSaved(false,'Save cancelled.')")).setPositiveButton("Save",(d,w)->new Thread(()->writeScreenshot(encoded)).start()).show());
 }
 void writeScreenshot(String encoded){
  Uri saved=null;String message="Screenshot could not be saved.";boolean ok=false;
  try{byte[] bytes=android.util.Base64.decode(encoded,android.util.Base64.DEFAULT);if(bytes.length==0||bytes.length>12*1024*1024)throw new IllegalArgumentException("Screenshot is too large.");
   BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,bounds);if(!"image/png".equals(bounds.outMimeType)||bounds.outWidth<1||bounds.outHeight<1||bounds.outWidth>4096||bounds.outHeight>4096||(long)bounds.outWidth*bounds.outHeight>12000000L)throw new IllegalArgumentException("Unsupported screenshot size or format.");
   ContentValues values=new ContentValues();values.put(MediaStore.Images.Media.DISPLAY_NAME,"MobiPC-capture-"+System.currentTimeMillis()+".png");values.put(MediaStore.Images.Media.MIME_TYPE,"image/png");values.put(MediaStore.Images.Media.RELATIVE_PATH,Environment.DIRECTORY_PICTURES+"/MobiPC");values.put(MediaStore.Images.Media.IS_PENDING,1);
   saved=getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values);if(saved==null)throw new IllegalStateException("Photo storage is unavailable.");try(OutputStream out=getContentResolver().openOutputStream(saved)){if(out==null)throw new IllegalStateException("Could not write to Photos.");out.write(bytes);out.flush();}
   ContentValues ready=new ContentValues();ready.put(MediaStore.Images.Media.IS_PENDING,0);getContentResolver().update(saved,ready,null,null);ok=true;message="Saved to Pictures/MobiPC.";
  }catch(Exception e){if(saved!=null)getContentResolver().delete(saved,null,null);message=e.getMessage()==null?message:e.getMessage();}
  final boolean success=ok;final String result=message;runOnUiThread(()->{toast(result);evaluate("window.mobipcNativeScreenshotSaved&&window.mobipcNativeScreenshotSaved("+success+","+JSONObject.quote(result)+")");});
 }
 void requestImageDownload(String raw){
  try{
   Uri u=Uri.parse(raw);if(!"https".equals(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null||raw.length()>2048){toast("Only a valid HTTPS image link can be downloaded.");return;}
   new AlertDialog.Builder(this).setTitle("Download this image?")
    .setMessage("Download from "+u.getHost()+" to the Downloads folder? Only download content you trust and have permission to use.")
    .setNegativeButton("Cancel",null).setPositiveButton("Download",(d,w)->{
     try{
      String name=URLUtil.guessFileName(u.toString(),null,"image/*");
      DownloadManager.Request req=new DownloadManager.Request(u).setTitle(name).setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED).setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,name);
      ((DownloadManager)getSystemService(DOWNLOAD_SERVICE)).enqueue(req);toast("Download started. Check Downloads.");
     }catch(Exception e){toast("Download could not start. Open the image link in a browser.");}
    }).show();
  }catch(Exception e){toast("That image link is not valid.");}
 }

 boolean isAllowedVoiceUrl(Uri uri){
  if(uri==null||!"https".equalsIgnoreCase(uri.getScheme())||uri.getHost()==null||uri.getUserInfo()!=null||(uri.getPort()!=-1&&uri.getPort()!=443))return false;
  String host=uri.getHost().toLowerCase(Locale.ROOT);
  return host.equals("google.com")||host.equals("www.google.com")||host.equals("youtube.com")||host.equals("www.youtube.com")||
   host.equals("instagram.com")||host.equals("www.instagram.com")||host.equals("chatgpt.com")||host.equals("www.chatgpt.com")||host.equals("www.bing.com")||host.equals("en.wikipedia.org");
 }
 void requestRemoteVoiceUrl(String raw){
  if(raw==null||raw.length()>1000||!session||!control||!CaptureService.ready)return;
  Uri uri=Uri.parse(raw);if(!isAllowedVoiceUrl(uri)){toast("Blocked: Android voice-open is limited to approved HTTPS websites.");return;}
  if(allowVoiceSites){openApprovedVoiceUrl(uri);return;}
  String host=uri.getHost();
  new AlertDialog.Builder(this).setTitle("Open this site on your phone?")
   .setMessage("The connected viewer requested "+host+". You may allow only this request, or allow the listed supported sites for this control session. Stop control to revoke session permission.")
   .setNegativeButton("Deny",null).setNeutralButton("Only once",(d,w)->openApprovedVoiceUrl(uri))
   .setPositiveButton("Allow this session",(d,w)->{if(session&&control&&CaptureService.ready){allowVoiceSites=true;openApprovedVoiceUrl(uri);}}).show();
 }

 void openApprovedVoiceUrl(Uri uri){if(!session||!control||!CaptureService.ready||!isAllowedVoiceUrl(uri))return;try{startActivity(new Intent(Intent.ACTION_VIEW,uri));}catch(Exception e){toast("No app or browser can open this site.");}}

 void voiceEvent(String state,String value){JSONObject event=new JSONObject();try{event.put("state",state);event.put("value",value);}catch(Exception ignored){}evaluate("window.mobipcNativeVoice&&window.mobipcNativeVoice("+event.toString()+")");}
 void startVoice(String lang){
  stopVoice();voiceLanguage="en-US".equals(lang)?"en-US":"hi-IN";
  if(!SpeechRecognizer.isRecognitionAvailable(this)){voiceEvent("error","Speech recognition is not available on this phone. Type a command instead.");return;}
  voiceRequested=true;
  if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED&&getPreferences(MODE_PRIVATE).getBoolean("voice-consent",false)){beginVoice();return;}
  new AlertDialog.Builder(this).setTitle("Use microphone for a voice command?")
   .setMessage("Speech is processed by your phone's speech provider and may be sent over the internet. Recording starts only after you continue and ends after one command.")
   .setNegativeButton("Cancel",(d,w)->{voiceRequested=false;voiceEvent("error","Voice cancelled.");})
   .setOnCancelListener(d->{voiceRequested=false;voiceEvent("error","Voice cancelled.");})
   .setPositiveButton("Continue",(d,w)->{if(!voiceRequested)return;getPreferences(MODE_PRIVATE).edit().putBoolean("voice-consent",true).apply();if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)beginVoice();else requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},43);}).show();
 }
 void beginVoice(){if(!voiceRequested)return;try{
  recognizer=SpeechRecognizer.createSpeechRecognizer(this);
  recognizer.setRecognitionListener(new RecognitionListener(){
   public void onReadyForSpeech(Bundle b){if(voiceRequested)voiceEvent("listening","");} public void onBeginningOfSpeech(){} public void onRmsChanged(float r){} public void onBufferReceived(byte[] b){} public void onEndOfSpeech(){} public void onEvent(int n,Bundle b){} public void onPartialResults(Bundle b){}
   public void onError(int e){if(!voiceRequested)return;stopVoice();voiceEvent("error",e==SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS?"Microphone permission denied.":e==SpeechRecognizer.ERROR_NO_MATCH||e==SpeechRecognizer.ERROR_SPEECH_TIMEOUT?"No speech understood. Try again.":"Speech recognition failed. Check network and speech service, or type a command.");}
   public void onResults(Bundle b){if(!voiceRequested)return;ArrayList<String> r=b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);String text=r!=null&&!r.isEmpty()?r.get(0):"";stopVoice();voiceEvent(text.isEmpty()?"error":"result",text.isEmpty()?"No speech understood. Try again.":text);}
  });
  Intent intent=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE,voiceLanguage);intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,3);recognizer.startListening(intent);
 }catch(Exception e){stopVoice();voiceEvent("error","Could not start speech recognition. Type a command instead.");}}
 void stopVoice(){voiceRequested=false;if(recognizer!=null){SpeechRecognizer r=recognizer;recognizer=null;try{r.cancel();r.destroy();}catch(Exception ignored){}}}
 void updateStatus(){status.setText("Screen: "+(CaptureService.running?"sharing":"off")+" • control: "+(control?"ON":"off"));}
 void toast(String m){Toast.makeText(this,m,Toast.LENGTH_LONG).show();}
 void evaluate(String js){if(web!=null)web.post(()->{if(web!=null)web.evaluateJavascript(js,null);});}
 static void frame(String b64){MainActivity a=current.get();if(a==null || a.web==null || !a.framePending.compareAndSet(false,true))return;long sequence=a.frameSequence.incrementAndGet();
  a.mainHandler.postDelayed(()->{if(a.frameSequence.get()==sequence)a.framePending.set(false);},500);
  a.web.post(()->{if(a.web==null){if(a.frameSequence.get()==sequence)a.framePending.set(false);return;}try{a.web.evaluateJavascript("window.mobipcNativeFrame&&window.mobipcNativeFrame('"+b64+"')",result->{if(a.frameSequence.get()==sequence)a.framePending.set(false);});}catch(Exception e){if(a.frameSequence.get()==sequence)a.framePending.set(false);}});
 }
 static void stopped(){MainActivity a=current.get();if(a!=null)a.runOnUiThread(()->{a.session=false;a.control=false;a.allowVoiceSites=false;a.updateStatus();a.evaluate("window.mobipcNativeStopped&&window.mobipcNativeStopped()");});}
 static void captureFailed(String message){MainActivity a=current.get();if(a!=null){String text=message==null||message.isBlank()?"Android could not start screen capture. Check permissions and retry.":message;a.runOnUiThread(()->{a.updateStatus();a.evaluate("window.mobipcNativeCaptureError&&window.mobipcNativeCaptureError("+JSONObject.quote(text)+")");});}}
 static void started(){MainActivity a=current.get();if(a!=null)a.runOnUiThread(a::updateStatus);}
 void stopCapture(){session=false;control=false;allowVoiceSites=false;if(ControlService.instance!=null)ControlService.instance.down=false;stopService(new Intent(this,CaptureService.class));stopped();}
 @Override protected void onDestroy(){if(Build.VERSION.SDK_INT>=33&&backCallback!=null)getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(backCallback);stopVoice();if(fileChooser!=null){fileChooser.onReceiveValue(null);fileChooser=null;}denyWebPermission();current.clear();if(web!=null){web.destroy();web=null;}super.onDestroy();}
}
