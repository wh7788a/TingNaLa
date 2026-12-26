// 停哪啦（TingNaLa） · © 2026 wh7788a · https://github.com/wh7788a/TingNaLa
// 仅限个人非商业使用，须保留并显示来源。详见 LICENSE。
@file:Suppress("DEPRECATION","OVERRIDE_DEPRECATION")
package com.wanghua.parking

import android.Manifest
import android.app.*
import android.os.*
import android.content.*
import android.content.pm.PackageManager
import android.graphics.*
import android.graphics.drawable.*
import android.location.*
import android.net.Uri
import android.provider.MediaStore
import android.text.*
import android.view.*
import android.widget.*
import com.amap.api.maps.*
import com.amap.api.maps.model.*
import com.amap.api.location.AMapLocationClient
import com.amap.api.location.AMapLocationClientOption
import com.amap.api.services.core.LatLonPoint
import com.amap.api.services.core.ServiceSettings
import com.amap.api.services.geocoder.GeocodeSearch
import com.amap.api.services.geocoder.RegeocodeQuery
import java.io.*
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.*

class MainActivity:Activity(),LocationListener{
    val green=0xff007b60.toInt()
    val accent=0xff10b981.toInt()
    val mint=0xffe2f5ef.toInt()
    val ink=0xff163532.toInt()
    val muted=0xff607975.toInt()
    val paper=0xfff2f7f6.toInt()
    val white=Color.WHITE
    val blue=0xff3478f6.toInt()
    val red=0xffba3c38.toInt()
    val match=-1
    val wrap=-2
    val prefs by lazy{getSharedPreferences("local",MODE_PRIVATE)}
    val db by lazy{Store(applicationContext)}
    val manager by lazy{getSystemService(LocationManager::class.java)}
    val handler=Handler(Looper.getMainLooper())
    val key get()=prefs.getString("map","").orEmpty()
    val capture=Uri.parse("content://com.wanghua.parking.camera/capture.jpg")
    var sdkClient:AMapLocationClient?=null
    var mapView:TextureMapView?=null
    var map:AMap?=null
    private var visibleCars=listOf<Pair<Vehicle,Spot>>()
    private var chosen:Spot?=null
    private val distances=mutableMapOf<Spot,TextView>()
    private lateinit var pins:PinLayer
    private lateinit var menuButton:View
    private lateinit var homeButton:View
    private var adjustOnFix=false
    private var draftStamp=0L
    private var savedAt=-1000L
    private var adjustAddress:TextView?=null
    private var addressAt:Spot?=null
    private var addressRequest=0
    private val resolveAddress=Runnable{
        val target=adjustTarget
        if(page=="adjust" && target!=null && ready && !needAdjustCenter){
            val pos=map?.projection?.fromScreenLocation(target.tip())
            if(pos!=null)loadAddress(pos)
        }
    }
    private fun loadAddress(pos:LatLng){
        val location=Spot(lat=pos.latitude,lon=pos.longitude,gps=false)
        val id=++addressRequest
        adjustAddress?.text=location.coord()
        Thread{
            val result=runCatching{
                val query=RegeocodeQuery(LatLonPoint(location.lat,location.lon),100f,GeocodeSearch.AMAP)
                val info=GeocodeSearch(applicationContext).getFromLocation(query)
                location.copy(title=info.building.orEmpty(),address=info.formatAddress.orEmpty())
            }.getOrDefault(location)
            runOnUiThread{
                if(!isDestroyed && id==addressRequest && page=="adjust"){
                    addressAt=result
                    adjustAddress?.text=result.address.ifBlank{location.coord()}
                }
            }
        }.start()
    }
    private fun requestAddress(){
        if(page!="adjust")return
        handler.removeCallbacks(resolveAddress)
        handler.postDelayed(resolveAddress,600)
    }
    var fix:Spot?=null
    var fixTime=0L
    var precision=0f
    var active=false
    var ready=false
    var fitted=false
    var page="home"
    var status="正在定位…"
    var waitingCamera=false
    private var refreshing=false
    private var nextRefresh=0L
    private var lastSdk=0L
    private var nativeStarted=false
    private var draft:Spot?=null
    private var draftNote=""
    private var draftPhoto:ByteArray?=null
    private var draftPrecision=0f
    private var manual=false
    private var dialog:Dialog?=null
    private var updateDraft:(()->Unit)?=null
    private var adjustTarget:ParkingPin?=null
    private var needAdjustCenter=false
    private var currentTitle:TextView?=null
    private var currentDetail:TextView?=null
    private val photoCache by lazy{File(cacheDir,"pending-photo.jpg")}
    private val fallback=Runnable{if(active && refreshing)nativeLocation()}
    private val timeout=Runnable{
        if(active && refreshing){
            refreshing=false
            nextRefresh=SystemClock.elapsedRealtime()+15000
            status="定位超时 · 点此重试"
            updateInfo()
        }
    }
    lateinit var root:FrameLayout
    lateinit var base:LinearLayout
    lateinit var mapBox:FrameLayout
    lateinit var card:LinearLayout
    lateinit var gpsText:TextView
    private lateinit var refreshButton:View
    var distanceText:TextView?=null
    var timeText:TextView?=null
    var hint:TextView?=null

    fun dp(n:Int)=(n*resources.displayMetrics.density).roundToInt()
    fun bg(c:Int,r:Int=16)=GradientDrawable().apply{setColor(c);cornerRadius=dp(r).toFloat()}
    fun txt(s:String,size:Int=14,c:Int=ink,bold:Boolean=false)=TextView(this).apply{
        text=s;textSize=size.toFloat();setTextColor(c);gravity=Gravity.CENTER_VERTICAL
        if(bold)setTypeface(Typeface.DEFAULT,Typeface.BOLD)
        includeFontPadding=false
    }
    fun col()=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
    fun row()=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL}
    fun View.pad(x:Int,y:Int=x){setPadding(dp(x),dp(y),dp(x),dp(y))}
    fun LinearLayout.put(v:View,w:Int=match,h:Int=wrap,weight:Float=0f,top:Int=0){
        addView(v,LinearLayout.LayoutParams(if(w>0)dp(w) else w,if(h>0)dp(h) else h,weight).apply{topMargin=dp(top)})
    }
    fun LinearLayout.gap(n:Int=10)=put(Space(this@MainActivity),n,n)
    fun button(s:String,c:Int=green,b:Int=white,action:()->Unit)=txt(s,15,c,true).apply{
        gravity=Gravity.CENTER;pad(13,9);minHeight=dp(42);background=RippleDrawable(android.content.res.ColorStateList.valueOf(0x22339988),bg(b,15),null)
        setOnClickListener{action()}
    }
    fun FrameLayout.float(v:View,gravity:Int,x:Int=14,y:Int=14){
        addView(v,FrameLayout.LayoutParams(wrap,wrap,gravity).apply{setMargins(dp(x),dp(y),dp(x),dp(y))})
        v.elevation=dp(3).toFloat()
    }
    fun field(value:String,tip:String,limit:Int=120)=EditText(this).apply{
        hint=tip;setText(value);setTextColor(ink);setHintTextColor(muted);textSize=15f
        background=bg(paper,12);pad(13,12);filters=arrayOf(InputFilter.LengthFilter(limit))
        setSingleLine(true);imeOptions=android.view.inputmethod.EditorInfo.IME_ACTION_DONE
    }
    fun toast(s:String)=Toast.makeText(this,s,Toast.LENGTH_SHORT).show()
    fun format(t:Long,pattern:String)=SimpleDateFormat(pattern,Locale.CHINA).format(Date(t))
    fun duration(t:Long):String{
        val minutes=max(0L,(System.currentTimeMillis()-t)/60000)
        return when{
            minutes<1->"刚刚"
            minutes<60->"${minutes} 分钟"
            minutes<1440->"${minutes/60} 小时 ${minutes%60} 分"
            else->"${minutes/1440} 天 ${minutes%1440/60} 小时"
        }
    }
    fun confirm(title:String,msg:String,ok:String,action:()->Unit){
        AlertDialog.Builder(this).setTitle(title).setMessage(msg).setNegativeButton("取消",null)
            .setPositiveButton(ok){_,_->action()}.show()
    }
    fun overlay(title:String,back:()->Unit):LinearLayout{
        closeLayer()
        val layer=col().apply{setBackgroundColor(paper)}
        layer.put(row().apply{
            pad(13,10);put(button("‹  返回"){back()},wrap);gap(14);put(txt(title,21,ink,true),0,wrap,1f)
        })
        val content=col().apply{pad(16,8)}
        layer.put(ScrollView(this).apply{addView(content)},match,0,1f)
        root.addView(layer,FrameLayout.LayoutParams(match,match))
        return content
    }
    fun closeLayer(){
        getSystemService(android.view.inputmethod.InputMethodManager::class.java)?.hideSoftInputFromWindow(root.windowToken,0)
        if(root.childCount>1)root.removeViewAt(1)
    }
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        root=FrameLayout(this)
        if(Build.VERSION.SDK_INT>=30){
            window.setDecorFitsSystemWindows(false)
            root.setOnApplyWindowInsetsListener{v,insets->
                val p=insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime() or WindowInsets.Type.displayCutout())
                v.setPadding(p.left,p.top,p.right,p.bottom);insets
            }
        }
        setContentView(root)
        base=col();root.addView(base,FrameLayout.LayoutParams(match,match))
        mapBox=FrameLayout(this);mapBox.setBackgroundColor(0xffe5f1ed.toInt())
        base.put(mapBox,match,0,1f)
        card=col();card.setBackgroundColor(white);base.put(card)
        if(key.isNotEmpty()) startMap()
        pins=PinLayer()
        mapBox.addView(pins,FrameLayout.LayoutParams(match,match))
        homeButton=button("‹  返回首页"){home()}
        mapBox.float(homeButton,Gravity.TOP or Gravity.START)
        menuButton=glyph(0).apply{
            background=bg(white,24);elevation=dp(3).toFloat();contentDescription="菜单"
            setOnClickListener{menu()}
        }
        mapBox.addView(menuButton,FrameLayout.LayoutParams(dp(48),dp(48),Gravity.TOP or Gravity.START).apply{
            setMargins(dp(15),dp(14),0,0)
        })
        gpsText=txt(status,12,muted,true).apply{background=bg(white,12);pad(11,7);setOnClickListener{locate()}}
        mapBox.float(gpsText,Gravity.BOTTOM or Gravity.START,14,32)
        refreshButton=FrameLayout(this).apply{
            addView(glyph(4),FrameLayout.LayoutParams(match,match))
            addView(ProgressBar(this@MainActivity).apply{visibility=View.GONE},FrameLayout.LayoutParams(dp(45),dp(45),Gravity.CENTER))
            background=RippleDrawable(android.content.res.ColorStateList.valueOf(0x22008268),bg(white,16),null)
            contentDescription="重新定位"
            elevation=dp(3).toFloat()
            setOnClickListener{locate()}
        }
        mapBox.addView(refreshButton,FrameLayout.LayoutParams(dp(48),dp(48),Gravity.BOTTOM or Gravity.END).apply{
            setMargins(0,0,dp(14),dp(32))
        })
        home()
        if(state?.getBoolean("draft")==true){
            draftVehicle=state.getString("vehicle","")
            if(state.containsKey("lat"))draft=Spot(lat=state.getDouble("lat"),lon=state.getDouble("lon"),
                gps=state.getBoolean("gps"),address=state.getString("address",""),title=state.getString("title",""))
            draftNote=state.getString("memo","")
            manual=state.getBoolean("manual");draftStamp=state.getLong("stamp")
            draftPrecision=state.getFloat("precision")
            waitingCamera=state.getBoolean("camera")
            if(state.getBoolean("photo"))draftPhoto=runCatching{photoCache.readBytes()}.getOrNull()
            showDraft()
        }else{
            photoCache.delete()
            File(cacheDir,"capture.jpg").delete()
        }
        if(!prefs.getBoolean("asked",false)){
            prefs.edit().putBoolean("asked",true).apply()
            permission()
        }
        handler.post(tick)
    }
    override fun onSaveInstanceState(b:Bundle){
        super.onSaveInstanceState(b)
        if(page=="draft" || page=="adjust"){
            b.putBoolean("draft",true);b.putString("vehicle",draftVehicle)
            draft?.let{
                b.putDouble("lat",it.lat);b.putDouble("lon",it.lon);b.putBoolean("gps",it.gps)
                b.putString("title",it.title);b.putString("address",it.address)
            }
            b.putString("memo",draftNote);b.putBoolean("manual",manual);b.putLong("stamp",draftStamp)
            b.putFloat("precision",draftPrecision);b.putBoolean("camera",waitingCamera)
            draftPhoto?.let{pic->runCatching{photoCache.writeBytes(pic);b.putBoolean("photo",true)}}
        }
    }
    val tick=object:Runnable{
        override fun run(){
            if(active){
                if(!fresh() && !refreshing && allowed() && SystemClock.elapsedRealtime()>=nextRefresh)startLocation()
                updateInfo()
            }
            handler.postDelayed(this,3000)
        }
    }
    fun permission(){
        requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION),1)
    }
    fun allowed()=checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED
    override fun onRequestPermissionsResult(code:Int,permissions:Array<out String>,results:IntArray){
        if(allowed())startLocation() else {status="点此开启定位权限";updateInfo()}
    }
    override fun onResume(){
        super.onResume()
        active=true;mapView?.onResume()
        if(page in listOf("home","overview","detail","past")){fitted=false;mapBox.post{fit()}}
        startLocation()
    }
    private fun stopRequests(){
        handler.removeCallbacks(timeout);handler.removeCallbacks(fallback)
        runCatching{manager.removeUpdates(this)}
        runCatching{sdkClient?.stopLocation()}
        nativeStarted=false;refreshing=false
    }
    override fun onPause(){
        active=false;stopRequests();mapView?.onPause();super.onPause()
    }
    override fun onDestroy(){
        dialog?.dismiss()
        handler.removeCallbacksAndMessages(null);sdkClient?.onDestroy();mapView?.onDestroy();super.onDestroy()
    }
    private fun locationEnabled()=if(Build.VERSION.SDK_INT>=28) manager.isLocationEnabled else
        manager.isProviderEnabled(LocationManager.GPS_PROVIDER)||manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    fun locate(){
        if(!allowed()){
            if(!shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_COARSE_LOCATION))
                startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:$packageName")))
            else permission()
            return
        }
        if(!locationEnabled()){
            startActivity(Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS));return
        }
        fitted=false
        startLocation(true)
        adjustOnFix=page=="adjust"
        if(fresh() && !adjustOnFix){fit();fitted=false}
    }
    fun startMap(){
        try{
            MapsInitializer.updatePrivacyShow(this,true,true);MapsInitializer.updatePrivacyAgree(this,true)
            AMapLocationClient.updatePrivacyShow(this,true,true);AMapLocationClient.updatePrivacyAgree(this,true)
            ServiceSettings.updatePrivacyShow(this,true,true);ServiceSettings.updatePrivacyAgree(this,true)
            ServiceSettings.getInstance().also{it.setApiKey(key);it.setProtocol(ServiceSettings.HTTPS)}
            MapsInitializer.setApiKey(key);AMapLocationClient.setApiKey(key)
            val mv=TextureMapView(this);mapView=mv;mv.onCreate(null)
            val m=mv.map?:error("map")
            map=m;mapBox.addView(mv,FrameLayout.LayoutParams(match,match))
            m.uiSettings.isZoomControlsEnabled=false
            m.uiSettings.isRotateGesturesEnabled=false
            m.uiSettings.isTiltGesturesEnabled=false
            m.setOnMapLoadedListener{ready=true;drawMarkers();fit();centerDraft()}
            m.addOnCameraChangeListener(object:AMap.OnCameraChangeListener{
                override fun onCameraChange(c:CameraPosition){
                    drawMarkers()
                    if(page=="adjust"){
                        addressRequest++;handler.removeCallbacks(resolveAddress)
                        adjustAddress?.text="拖动地图，让图钉尖端对准停车位置"
                    }
                }
                override fun onCameraChangeFinish(c:CameraPosition){drawMarkers();requestAddress()}
            })
            m.setOnMapLongClickListener{pos->
                if(page=="adjust") map?.moveCamera(CameraUpdateFactory.changeLatLng(pos))
            }
            sdkClient=AMapLocationClient(applicationContext).apply{
                setLocationOption(AMapLocationClientOption().setInterval(3000).setNeedAddress(true)
                    .setLocationCacheEnable(false).setLocationMode(AMapLocationClientOption.AMapLocationMode.Hight_Accuracy))
                setLocationListener{loc->
                    if(loc!=null)runOnUiThread{
                        if(active){
                            if(loc.errorCode==0){
                                receive(Spot(lat=loc.latitude,lon=loc.longitude,gps=loc.coordType.equals("WGS84",true),
                                    title=loc.poiName.orEmpty(),address=loc.address.orEmpty()),loc.accuracy,loc.time,true)
                            }else{
                                if(!fresh() && refreshing)status=if(loc.errorCode==7)"请检查高德 Key" else "正在尝试系统定位…"
                                nativeLocation();updateInfo()
                            }
                        }
                    }
                }
            }
        }catch(e:Throwable){
            mapBox.removeAllViews();map=null;mapView=null;sdkClient=null
            toast("地图暂不可用，已切换到系统定位")
        }
    }
    fun startLocation(force:Boolean=false){
        if(!active)return
        stopRequests()
        if(!allowed() || !locationEnabled()){
            status=if(!allowed())"点此开启定位权限" else "点此开启手机定位"
            nextRefresh=SystemClock.elapsedRealtime()+15000
            updateInfo();return
        }
        refreshing=true
        status=if(force)"正在重新定位…" else "正在定位…"
        if(force)lastSdk=0L
        handler.postDelayed(timeout,16000)
        if(sdkClient==null)nativeLocation() else{
            handler.postDelayed(fallback,4000)
            runCatching{sdkClient?.startLocation()}.onFailure{nativeLocation()}
        }
        updateInfo()
    }
    fun nativeLocation(){
        if(nativeStarted || !active || !allowed())return
        for(p in listOf(LocationManager.GPS_PROVIDER,LocationManager.NETWORK_PROVIDER)){
            runCatching{
                if(manager.isProviderEnabled(p)){
                    manager.requestLocationUpdates(p,2500L,0f,this)
                    nativeStarted=true
                }
            }
        }
        if(!nativeStarted && sdkClient==null)status="请开启精确定位"
    }
    override fun onLocationChanged(loc:Location){
        if(!active)return
        val elapsed=loc.elapsedRealtimeNanos/1000000
        val now=SystemClock.elapsedRealtime()
        // Some providers report a wall-clock epoch instead of a boot-relative timestamp.
        val age=if(elapsed<=0 || elapsed>now+2000)System.currentTimeMillis()-loc.time else now-elapsed
        if(age !in -2000L..45000L)return
        if(!refreshing && lastSdk>0 && SystemClock.elapsedRealtime()-lastSdk<10000L && loc.accuracy>=precision)return
        receive(Spot(lat=loc.latitude,lon=loc.longitude,gps=true),loc.accuracy,System.currentTimeMillis()-age,false)
    }
    override fun onStatusChanged(provider:String?,status:Int,extras:Bundle?){}
    override fun onProviderEnabled(provider:String){if(active)startLocation()}
    override fun onProviderDisabled(provider:String){
        if(!locationEnabled()){stopRequests();status="点此开启手机定位";updateInfo()}
    }
    fun fresh()=fix!=null && SystemClock.elapsedRealtime()-fixTime<45000L
    fun receive(s:Spot,accuracy:Float,time:Long,fromSdk:Boolean){
        val now=SystemClock.elapsedRealtime()
        val age=System.currentTimeMillis()-time
        if(age !in -2000L..45000L || !s.lat.isFinite() || !s.lon.isFinite())return
        val stamp=now-age.coerceAtLeast(0L)
        if(refreshing && (age>15000 || stamp<=fixTime))return
        if(!refreshing && stamp+1500<fixTime)return
        if(fromSdk && accuracy>50f)nativeLocation()
        if(fresh() && accuracy>max(50f,precision*2) && now-fixTime<30000)return
        // A coarse network fix may arrive well before the GPS result.
        // Reframe when the refined position would be outside the current map.
        if(fitted && ready && page!="adjust" && fix!=null){
            val movement=metres(fix!!,s)?:0f
            if(movement>25f){
                val pos=map?.projection?.toScreenLocation(point(s))
                if(pos==null || pos.x !in dp(22)..(mapBox.width-dp(22)) ||
                    pos.y !in dp(45)..(mapBox.height-dp(40)))fitted=false
            }
        }
        if(fromSdk)lastSdk=if(accuracy<=50f)now else 0L
        refreshing=false
        handler.removeCallbacks(timeout);handler.removeCallbacks(fallback)
        fix=s;fixTime=stamp;precision=accuracy
        status=if(accuracy>0)"定位精度约 ${ceil(accuracy).toInt()} 米" else "已定位"
        if(page=="adjust" && adjustOnFix){
            adjustOnFix=false
            map?.moveCamera(CameraUpdateFactory.changeLatLng(point(s)))
        }
        if(page=="draft" && !manual && (draft==null || now-draftStamp>=45000 || (draftPrecision>50f && accuracy in 0.1f..50f))){
            draft=s;draftStamp=stamp;draftPrecision=accuracy;updateDraft?.invoke()
        }
        drawMarkers();updateInfo()
        if(!fitted && page!="adjust")fit()
        centerDraft()
    }
    fun point(s:Spot):LatLng{
        val p=LatLng(s.lat,s.lon)
        return if(!s.gps||map==null)p else CoordinateConverter(this).from(CoordinateConverter.CoordType.GPS).coord(p).convert()?:p
    }
    fun metres(a:Spot,b:Spot):Float?{
        val d=FloatArray(1)
        if(a.gps==b.gps)Location.distanceBetween(a.lat,a.lon,b.lat,b.lon,d)
        else if(map!=null){
            val x=point(a);val y=point(b);Location.distanceBetween(x.latitude,x.longitude,y.latitude,y.longitude,d)
        }else return null
        return d[0]
    }
    // All three views use the same asset and anchor, at the bottom tip.
    private fun pinBitmap(color:Int):Bitmap{
        val w=dp(11)*2
        val h=dp(27)
        val bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
        val canvas=Canvas(bitmap)
        canvas.scale(w/22f,h/27f)
        val path=Path().apply{
            moveTo(11f,26.25f)
            cubicTo(10.5f,26.25f,10.2f,25.95f,9.65f,25.45f)
            cubicTo(6.2f,22f,1.25f,16.25f,1.25f,10.75f)
            cubicTo(1.25f,5.36f,5.62f,1f,11f,1f)
            cubicTo(16.38f,1f,20.75f,5.36f,20.75f,10.75f)
            cubicTo(20.75f,16.25f,15.8f,22f,12.35f,25.45f)
            cubicTo(11.8f,25.95f,11.5f,26.25f,11f,26.25f)
            close()
        }
        val p=Paint(Paint.ANTI_ALIAS_FLAG)
        p.color=white;p.style=Paint.Style.STROKE;p.strokeWidth=1.5f
        canvas.drawPath(path,p)
        p.color=color;p.style=Paint.Style.FILL
        canvas.drawPath(path,p)
        p.color=white
        canvas.drawCircle(11f,10.75f,4.25f,p)
        return bitmap
    }
    private val userPin by lazy{pinBitmap(blue)}
    private val carPin by lazy{pinBitmap(accent)}
    private fun drawPin(c:Canvas,bitmap:Bitmap,x:Float,y:Float){
        c.drawBitmap(bitmap,x-bitmap.width/2f,y-bitmap.height,null)
    }
    private fun drawMarkers(){if(::pins.isInitialized)pins.invalidate()}
    fun fit(){
        val m=map?:return
        if(!ready || page=="adjust" || mapBox.height<dp(100))return
        val positions=listOfNotNull(fix)+visibleCars.map{it.second}
        val first=positions.firstOrNull()?:return
        val points=positions.map{point(it)}
        val update=if(positions.all{(metres(first,it)?:0f)<25f})
            CameraUpdateFactory.newLatLngZoom(points.first(),17f)
        else {
            val bounds=LatLngBounds.builder()
            points.forEach{bounds.include(it)}
            CameraUpdateFactory.newLatLngBounds(bounds.build(),minOf(dp(90),mapBox.height/3,mapBox.width/3))
        }
        m.moveCamera(update);fitted=fix!=null
        pins.postInvalidateOnAnimation()
    }
    fun privacy(){
        runCatching{startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://lbs.amap.com/pages/privacy/")))}
            .onFailure{toast("请访问 lbs.amap.com/pages/privacy/")}
    }
    private inner class PinLayer:View(this@MainActivity){
        private val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{textAlign=Paint.Align.CENTER}
        private val targets=mutableListOf<Pair<RectF,Spot>>()
        private var pressedSpot:Spot?=null
        override fun onTouchEvent(event:MotionEvent):Boolean{
            if(page!="overview")return false
            val hit=targets.lastOrNull{it.first.contains(event.x,event.y)}?.second
            when(event.actionMasked){
                MotionEvent.ACTION_DOWN->pressedSpot=hit
                MotionEvent.ACTION_CANCEL->pressedSpot=null
                MotionEvent.ACTION_UP->{
                    if(hit!=null && pressedSpot==hit)detail(hit)
                    pressedSpot=null
                    return true
                }
            }
            return pressedSpot!=null
        }
        override fun onDraw(c:Canvas){
            targets.clear()
            if(page=="adjust")return
            val cx=width/2f;val cy=height/2f
            val radius=min(cx*.76f,cy*.62f)
            if(map==null){
                paint.style=Paint.Style.STROKE;paint.strokeWidth=dp(1).toFloat()
                paint.color=0xffc5ded7.toInt()
                for(k in 1..3)c.drawCircle(cx,cy,radius*k/3,paint)
                c.drawLine(cx-radius,cy,cx+radius,cy,paint);c.drawLine(cx,cy-radius,cx,cy+radius,paint)
                paint.style=Paint.Style.FILL;paint.textSize=dp(12).toFloat();paint.color=muted
                c.drawText("北",cx,cy-radius-dp(8),paint)
                c.drawText("方位示意 · 上北下南",cx,height-dp(10).toFloat(),paint)
                if(fix==null && visibleCars.isEmpty())c.drawText("等待定位",cx,cy,paint)
            }else if(!ready)return
            val origin=fix?:visibleCars.firstOrNull()?.second?:return
            val scale=radius*.85f/max(5f,visibleCars.maxOfOrNull{metres(origin,it.second)?:0f}?:0f)
            var unknown=0
            fun project(s:Spot):PointF?{
                map?.let{m->
                    val pos=m.projection.toScreenLocation(point(s))?:return null
                    return PointF(pos.x.toFloat(),pos.y.toFloat())
                }
                if(s.gps!=origin.gps){
                    unknown++
                    return PointF(cx,cy+radius+dp(20))
                }
                val out=FloatArray(2)
                Location.distanceBetween(origin.lat,origin.lon,s.lat,s.lon,out)
                val angle=Math.toRadians(out[1].toDouble())
                return PointF(cx+(sin(angle)*out[0]*scale).toFloat(),cy-(cos(angle)*out[0]*scale).toFloat())
            }
            val me=fix?.let{project(it)}
            val used=mutableListOf<RectF>()
            if(page=="overview"){
                for(control in listOf(homeButton,refreshButton,gpsText)){
                    if(control.visibility==View.VISIBLE)used.add(RectF(control.left.toFloat(),control.top.toFloat(),
                        control.right.toFloat(),control.bottom.toFloat()))
                }
            }
            if(me!=null)used.add(RectF(me.x-dp(18),me.y-dp(37),me.x+dp(18),me.y+dp(9)))
            paint.textSize=dp(12).toFloat();paint.typeface=Typeface.DEFAULT_BOLD
            for((car,spot) in visibleCars){
                val pos=project(spot)?:continue
                if(pos.x !in 0f..width.toFloat() || pos.y !in 0f..height.toFloat())continue
                val overview=page=="overview"
                val label=if(car.name.length>7)car.name.take(6)+"…" else car.name
                val plate=car.plate.trim()
                val lineWidth=max(paint.measureText(label),paint.measureText(plate))
                val half=if(overview)max(dp(22).toFloat(),lineWidth/2+dp(10)) else dp(20).toFloat()
                val tall=dp(if(!overview)38 else if(plate.isEmpty())56 else 73)
                fun region(x:Float,y:Float)=RectF(x-half,y-tall,x+half,y+dp(6))
                var box=region(pos.x,pos.y)
                fun available(b:RectF)=b.left>=0 && b.right<=width && b.top>=0 && b.bottom<=height &&
                    used.none{RectF.intersects(it,b)}
                // Reserve actual coordinates. Offset only the artwork, with a leader to its anchor.
                if(!available(box)){
                    loop@for(ring in 1..12)for(i in 0 until ring*8){
                        val angle=Math.PI*2*i/(ring*8)
                        val candidate=region(pos.x+(cos(angle)*dp(24)*ring).toFloat(),pos.y+(sin(angle)*dp(24)*ring).toFloat())
                        if(available(candidate)){box=candidate;break@loop}
                    }
                }
                used.add(box)
                val x=box.centerX();val y=box.bottom-dp(6)
                paint.strokeWidth=dp(2).toFloat();paint.color=0xaa008268.toInt()
                if(!overview && me!=null && (map!=null || origin.gps==spot.gps)){
                    paint.pathEffect=DashPathEffect(floatArrayOf(dp(5).toFloat(),dp(4).toFloat()),0f)
                    c.drawLine(me.x,me.y,pos.x,pos.y,paint);paint.pathEffect=null
                }
                if(x!=pos.x || y!=pos.y){
                    c.drawLine(pos.x,pos.y,x,y,paint);c.drawCircle(pos.x,pos.y,dp(3).toFloat(),paint)
                }
                if(overview){
                    targets.add(box to spot)
                    paint.color=white
                    c.drawRoundRect(box.left+dp(2),box.top+dp(2),box.right-dp(2),y-dp(29),dp(10).toFloat(),dp(10).toFloat(),paint)
                    paint.color=green
                    c.drawText(label,x,box.top+dp(20),paint)
                    if(plate.isNotEmpty()){
                        paint.color=ink
                        c.drawText(plate,x,y-dp(36),paint)
                    }
                }else{
                    paint.color=0x3510b981
                    c.drawCircle(x,y-dp(16),dp(19).toFloat(),paint)
                }
                drawPin(c,carPin,x,y)
            }
            if(me!=null)drawPin(c,userPin,me.x,me.y)
            if(unknown>0){
                paint.textSize=dp(11).toFloat();paint.color=muted
                c.drawText("部分车位坐标需启用高德地图查看方位",cx,dp(86).toFloat(),paint)
            }
        }
    }
    private fun distance(d:Float?)=when{
        d==null->""
        d<1000->"${d.roundToInt()} 米"
        else->String.format(Locale.CHINA,"%.2f 公里",d/1000)
    }
    fun updateInfo(){
        val a=fix;val b=chosen
        gpsText.text=status
        updateDraft?.invoke()
        gpsText.setTextColor(if(!refreshing && fresh() && precision<=50)green else muted)
        if(chosen==null){
            val here=a?.takeIf{fresh()}
            currentTitle?.text=here?.title?.ifBlank{"我的位置"}?:"我的位置"
            currentDetail?.text=if(here==null)status else here.address.takeIf{it.isNotBlank() && it!=here.title}?:here.coord()
        }
        val d=if(a!=null&&b!=null&&fresh())metres(a,b) else null
        distanceText?.text=distance(d)
        for((s,label) in distances)label.text=distance(if(a!=null && fresh())metres(a,s) else null)
        (refreshButton as? FrameLayout)?.getChildAt(1)?.visibility=if(refreshing)View.VISIBLE else View.GONE
        hint?.text=if(d==null)"" else "直线距离"
        if(b!=null)timeText?.text=format(b.time,"MM月dd日 HH:mm")+"  ·  "+(if(System.currentTimeMillis()-b.time<60000)"刚刚" else "已停 "+duration(b.time))
    }
    private fun home()=renderMap("home",emptyList())
    private fun overview(){
        val list=db.overview()
        if(list.isEmpty()){toast("还没有停车记录");return}
        renderMap("overview",list)
    }
    private fun detail(s:Spot,history:Boolean=false){
        val car=db.vehicles(true).firstOrNull{it.id==s.vehicle}?:return
        renderMap(if(history)"past" else "detail",listOf(car to s))
    }
    private fun renderMap(mode:String,items:List<Pair<Vehicle,Spot>>){
        closeLayer();page=mode;visibleCars=items
        menuButton.visibility=if(mode=="home")View.VISIBLE else View.GONE
        homeButton.visibility=if(mode=="home")View.GONE else View.VISIBLE
        chosen=if(mode=="detail" || mode=="past")items.single().second else null
        fitted=false
        card.removeAllViews();card.pad(18,16)
        currentTitle=null;currentDetail=null;distanceText=null;timeText=null;hint=null;distances.clear()
        val s=chosen
        if(mode=="overview"){
            card.put(row().apply{
                put(txt("上次停车",20,ink,true),0,wrap,1f)
                put(txt("${items.size} 辆车",13,green,true).apply{background=bg(mint,10);pad(10,5)},wrap)
            })
            val list=col()
            for((v,spot) in items){
                list.put(row().apply{
                    background=RippleDrawable(android.content.res.ColorStateList.valueOf(mint),bg(white),null)
                    put(glyph(5+v.icon).apply{background=bg(mint,13)},40,40);gap(12)
                    put(col().apply{
                        put(txt(v.name,16,ink,true).apply{maxLines=1;ellipsize=TextUtils.TruncateAt.END})
                        if(v.plate.isNotBlank())put(txt(v.plate,13,green,true),top=3)
                    },0,wrap,1f)
                    gap(4)
                    put(col().apply{
                        gravity=Gravity.END
                        val dist=txt("",15,green,true);distances[spot]=dist;put(dist,wrap)
                        put(txt(format(spot.time,"M月d日 HH:mm"),12,muted),wrap,top=3)
                    },wrap)
                    gap(10);put(txt("›",22,muted),wrap)
                    setOnClickListener{detail(spot)}
                },match,64)
            }
            card.put(ScrollView(this).apply{addView(list)},match,minOf(items.size*64,224,(resources.configuration.screenHeightDp*.32).toInt()),top=8)
        }else if(s==null){
            currentTitle=txt("",21,ink,true).apply{maxLines=1;ellipsize=TextUtils.TruncateAt.END}
            currentDetail=txt("",14,muted).apply{maxLines=2;ellipsize=TextUtils.TruncateAt.END}
            card.put(row().apply{
                put(View(this@MainActivity).apply{background=bg(blue,6)},10,10)
                gap(8);put(currentTitle!!,0,wrap,1f)
            })
            card.put(currentDetail!!,top=7)
        }else{
            card.put(row().apply{
                val car=items.single().first
                put(col().apply{
                    background=bg(mint,9);pad(9,5)
                    put(txt(car.name,15,green,true).apply{
                        maxWidth=dp(144);maxLines=1;ellipsize=TextUtils.TruncateAt.END},wrap)
                    if(car.plate.isNotBlank())put(txt(car.plate,13,green,true).apply{maxWidth=dp(144)},wrap,top=3)
                },wrap)
                gap(9);timeText=txt("",12,muted);put(timeText!!,0,wrap,1f)
            })
            card.put(row().apply{
                put(txt(s.label(),21,ink,true).apply{maxLines=1;ellipsize=TextUtils.TruncateAt.END},0,wrap,1f)
                gap(8);distanceText=txt("",21,green,true);put(distanceText!!,wrap)
            },top=12)
            card.put(row().apply{
                val sub=if(s.address.isNotBlank()&&s.address!=s.label())s.address else s.coord()
                put(txt(sub,13,muted).apply{maxLines=1;ellipsize=TextUtils.TruncateAt.END},0,wrap,1f)
                gap(6);hint=txt("",12,muted);put(hint!!,wrap)
            },top=5)
            if(s.photo || s.info().isNotBlank())card.put(row().apply{
                background=bg(paper,13);pad(12,8)
                if(s.photo){
                    val image=ImageView(this@MainActivity).apply{scaleType=ImageView.ScaleType.CENTER_CROP;contentDescription="查看停车照片"}
                    db.photo(s.id)?.let{image.setImageBitmap(BitmapFactory.decodeByteArray(it,0,it.size,BitmapFactory.Options().apply{inSampleSize=8}))}
                    put(image,44,44);gap(10);setOnClickListener{zoom(s)}
                }
                val info=s.info()
                put(txt(info.ifBlank{"查看照片"},14,ink,true).apply{
                    maxLines=3;ellipsize=TextUtils.TruncateAt.END
                    if(info.isNotBlank())setOnClickListener{AlertDialog.Builder(this@MainActivity).setTitle("备注").setMessage(info).setPositiveButton("关闭",null).show()}
                },0,wrap,1f)
            },top=12)
        }
        if(mode!="overview")card.put(row().apply{
            if(s==null){
                put(button("上次停车",green,mint){overview()},0,52,1f)
                gap();put(button("记停车",white,green){newDraft()},0,52,1f)
            }else put(button("高德找车",white,green){navigate(s)},match,52)
        },top=16)
        card.alpha=.5f;card.animate().alpha(1f).setDuration(150).start()
        updateInfo();drawMarkers()
        mapBox.addOnLayoutChangeListener(object:View.OnLayoutChangeListener{
            override fun onLayoutChange(v:View,l:Int,t:Int,r:Int,b:Int,ol:Int,ot:Int,or:Int,ob:Int){
                v.removeOnLayoutChangeListener(this)
                if(mode==page){fit();drawMarkers()}
            }
        })
        mapBox.requestLayout()
        mapBox.post{if(mode==page){fit();drawMarkers()}}
    }
    fun navigate(s:Spot){
        runCatching{startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(s.route())).setPackage("com.autonavi.minimap"))}
            .onFailure{toast("未能打开高德地图，请确认已安装并更新")}
    }
    fun zoom(s:Spot){db.photo(s.id)?.let{showImage(it)}}
    private fun showImage(data:ByteArray){
        val viewer=Dialog(this,android.R.style.Theme_Material_NoActionBar_Fullscreen)
        viewer.setContentView(ImageView(this).apply{
            setImageBitmap(BitmapFactory.decodeByteArray(data,0,data.size));scaleType=ImageView.ScaleType.FIT_CENTER
            setOnClickListener{viewer.dismiss()}
        });viewer.show()
    }
    private fun Vehicle.displayLabel(selected:Boolean=false):String {
        val heading=if(selected)"$name  ✓" else name
        return if(plate.isBlank())heading else "$heading\n${plate.trim()}"
    }

    fun history(){
        page="history"
        val content=overlay("停车历史"){home()}
        val cars=db.vehicles(true)
        val byId=cars.associateBy{it.id}
        var filter=""
        val filters=row()
        if(cars.size>1)content.put(HorizontalScrollView(this).apply{
            isHorizontalScrollBarEnabled=false;addView(filters)
        },top=4)
        val search=field("","搜索车牌、地点、车位或备注").apply{background=bg(white)}
        if(cars.size>1)content.gap(10)
        content.put(search)
        content.put(txt("轻点查看位置，长按删除记录",12,muted),top=9)
        val list=col();content.put(list)
        fun render(){
            list.removeAllViews()
            val rows=db.read(query=search.text.toString().trim(),vehicle=filter)
            val newest=cars.map{db.read(true,vehicle=it.id).firstOrNull()?.id}.toSet()
            if(rows.isEmpty())list.put(txt(if(search.length()==0)"还没有停车记录" else "未找到匹配记录",16,muted),top=28)
            var day=""
            for(s in rows){
                val date=format(s.time,"yyyy 年 M 月 d 日  E")
                if(date!=day){list.put(txt(date,14,muted,true),top=21);day=date}
                val car=byId[s.vehicle]
                list.put(row().apply{
                    background=bg(white);pad(13)
                    put(glyph(5+(car?.icon?:0)).apply{background=bg(mint,14)},44,46)
                    gap(11);put(col().apply{
                        val latest=s.id in newest
                        val time=format(s.time,"HH:mm")
                        put(row().apply{
                            put(col().apply{
                                put(txt(car?.name?:"车辆",15,ink,true))
                                if(car!=null && car.plate.isNotBlank())put(txt(car.plate,13,green,true),top=2)
                            },0,wrap,1f)
                            gap(5)
                            put(col().apply{
                                gravity=Gravity.END
                                put(txt(time,12,muted),wrap)
                                if(latest)put(txt("最新",11,green,true),wrap,top=2)
                            },wrap)
                        })
                        gap(3)
                        put(txt(s.label(),16,ink,true).apply{maxLines=2;ellipsize=TextUtils.TruncateAt.END},top=4)
                        put(txt(s.info().ifBlank{s.coord()},13,muted).apply{maxLines=2;ellipsize=TextUtils.TruncateAt.END},top=4)
                    },0,wrap,1f);if(s.photo)put(txt("图片",11,green,true).apply{background=bg(mint,8);pad(6,4)},wrap);put(txt("  ›",24,muted),wrap)
                    setOnClickListener{detail(s,true)}
                    setOnLongClickListener{
                        confirm("删除这条记录？",format(s.time,"MM 月 dd 日 HH:mm")+"  "+s.label(),"删除"){
                            db.remove(s.id);render()
                        };true
                    }
                },top=10)
            }
        }
        fun drawFilters(){
            filters.removeAllViews()
            for(v in listOf(Vehicle("","全部"))+cars){
                val current=filter==v.id
                filters.put(button(v.displayLabel(),if(current)white else green,if(current)green else white){
                    filter=v.id;drawFilters();render()
                },wrap);filters.gap(8)
            }
        }
        if(cars.size>1)drawFilters()
        render()
        search.addTextChangedListener(object:TextWatcher{
            override fun beforeTextChanged(a:CharSequence?,i:Int,j:Int,k:Int){}
            override fun onTextChanged(a:CharSequence?,i:Int,j:Int,k:Int){}
            override fun afterTextChanged(a:Editable?){render()}
        })
    }
    private var draftVehicle=""
    private fun activeCar():Vehicle{
        val cars=db.vehicles()
        return cars.firstOrNull{it.id==prefs.getString("vehicle","")}?:cars.first()
    }
    private fun selectCar(id:String){prefs.edit().putString("vehicle",id).apply()}
    private fun manageCars(){
        page="cars"
        val box=overlay("车辆管理"){home()}
        val cars=db.vehicles(true)
        val activeCount=cars.count{!it.archived}
        fun change(vehicle:Vehicle?){
            val nameInput=field(vehicle?.name.orEmpty(),"车辆名称（必填）",24)
            val plate=field(vehicle?.plate.orEmpty(),"车牌号（选填）",16)
            var icon=vehicle?.icon?:0
            val icons=col()
            fun refreshIcons(){
                icons.removeAllViews()
                val perRow=if(resources.configuration.screenWidthDp>=350 && resources.configuration.fontScale<1.25f)4 else 3
                for(group in vehicleTypes.indices.chunked(perRow)){
                    val strip=row()
                    for(i in group){
                        if(strip.childCount>0)strip.gap(6)
                        strip.put(col().apply{
                            isSelected=i==icon
                            background=bg(if(isSelected)mint else paper,12).apply{
                                if(i==icon)setStroke(dp(1),accent)
                            }
                            gravity=Gravity.CENTER
                            put(glyph(5+i),30,30)
                            put(txt(vehicleTypes[i],12,if(isSelected)green else muted,isSelected),wrap)
                            setOnClickListener{icon=i;refreshIcons()}
                        },0,60,1f)
                    }
                    icons.put(strip,top=if(icons.childCount==0)0 else 6)
                }
            }
            refreshIcons()
            val holder=col().apply{pad(20,10);put(nameInput);put(plate,top=12);put(txt("车辆类型",13,muted,true),top=14);put(icons,top=8)}
            val prompt=AlertDialog.Builder(this).setTitle(if(vehicle==null)"添加车辆" else "修改车辆")
                .setView(ScrollView(this).apply{addView(holder)}).setPositiveButton("完成",null).setNegativeButton("取消",null).create()
            prompt.show()
            prompt.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener{
                val name=nameInput.text.toString().trim()
                if(name.isBlank()){nameInput.error="请填写车辆名称";return@setOnClickListener}
                val next=(vehicle?:Vehicle(name=name)).copy(name=name,plate=plate.text.toString().trim(),icon=icon)
                if(runCatching{db.putVehicle(next)}.isFailure){nameInput.error="车辆名称重复或无法保存";return@setOnClickListener}
                prompt.dismiss();manageCars()
            }
        }
        box.put(button("＋  添加车辆",white,green){change(null)},match,50)
        for(v in cars){
            val count=db.countFor(v.id)
            box.put(col().apply{
                background=bg(white,18);pad(14)
                put(row().apply{
                    put(glyph(5+v.icon).apply{background=bg(if(v.archived)paper else mint,12)},42,42);gap(12)
                    put(col().apply{
                        put(txt(v.name,17,ink,true))
                        if(v.plate.isNotBlank())put(txt(v.plate,13,muted),top=3)
                    },0,wrap,1f)
                    if(v.archived)put(txt("已归档",12,muted),wrap)
                })
                put(row().apply{
                    put(txt("${count} 条记录",13,muted),0,wrap,1f)
                    put(button("修改"){change(v)},wrap)
                    if(v.archived)put(button("恢复"){db.putVehicle(v.copy(archived=false));manageCars()},wrap)
                    if(activeCount>1 || v.archived){
                        if(count==0)put(button("删除",red,white){
                            confirm("删除车辆？",v.displayLabel(),"删除"){
                                if(db.removeVehicle(v))manageCars() else toast("无法删除此车")
                            }
                        },wrap)
                        else if(!v.archived)put(button("归档",muted,white){
                            confirm("归档车辆？",v.displayLabel()+"\n\n停车历史会保留，记停车和上次停车将隐藏这辆车。可随时恢复。","归档"){
                                db.putVehicle(v.copy(archived=true));manageCars()
                            }
                        },wrap)
                    }
                },top=7)
                setOnClickListener{change(v)}
            },top=12)
        }
    }
    private fun newDraft(){
        if(page!="home" || chosen!=null || dialog!=null || SystemClock.elapsedRealtime()-savedAt<950)return
        draft=fix?.takeIf{fresh()}
        draftStamp=fixTime;draftPrecision=precision
        manual=false
        draftNote="";draftPhoto=null;draftVehicle=activeCar().id
        showDraft()
        if(draft==null && !refreshing && allowed())startLocation()
    }
    private fun discardDraft(){
        draft=null;draftPhoto=null;draftNote="";manual=false
        photoCache.delete();File(cacheDir,"capture.jpg").delete()
        updateDraft=null;dialog=null
        home()
    }
    private fun showDraft(){
        page="draft"
        val sheet=Dialog(this)
        dialog=sheet
        sheet.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val box=col().apply{background=bg(white,24);pad(20)}
        val memo=field(draftNote,"备注，例如 B2 区 032 号",300).apply{
            setSingleLine(false);maxLines=3;minLines=2;gravity=Gravity.TOP
            addTextChangedListener(object:TextWatcher{
                override fun beforeTextChanged(s:CharSequence?,a:Int,b:Int,c:Int){}
                override fun onTextChanged(s:CharSequence?,a:Int,b:Int,c:Int){draftNote=s.toString()}
                override fun afterTextChanged(s:Editable?){}
            })
        }
        box.put(txt("记停车",21,ink,true))
        val cars=db.vehicles()
        if(cars.none{it.id==draftVehicle})draftVehicle=activeCar().id
        if(cars.size>1){
            val choices=row()
            val scroll=HorizontalScrollView(this).apply{isHorizontalScrollBarEnabled=false;addView(choices)}
            fun redraw(){
                choices.removeAllViews()
                for(v in cars){
                    val selected=v.id==draftVehicle
                    val chip=button(v.displayLabel(selected),if(selected)white else green,if(selected)green else mint){
                        draftVehicle=v.id;redraw()
                    }
                    choices.put(chip,wrap);choices.gap(8)
                    if(selected)chip.post{scroll.scrollTo(maxOf(0,chip.right-scroll.width+dp(8)),0)}
                }
            }
            redraw();box.put(scroll,top=14)
        }
        val adjustButton=button("在地图上修正位置",green,paper){}
        box.put(adjustButton,top=14)
        box.put(memo,top=12)
        val photos=row()
        fun renderPhoto(){
            photos.removeAllViews()
            val data=draftPhoto
            if(data!=null){
                photos.put(ImageView(this).apply{
                    scaleType=ImageView.ScaleType.CENTER_CROP
                    setImageBitmap(BitmapFactory.decodeByteArray(data,0,data.size,BitmapFactory.Options().apply{inSampleSize=4}))
                    contentDescription="查看图片";setOnClickListener{showImage(data)}
                },54,54);photos.gap(8)
            }
            photos.put(button(if(data==null)"＋  添加图片" else "更换图片",green,paper){
                AlertDialog.Builder(this).setItems(arrayOf("拍照","从相册选择")){_,which->
                    waitingCamera=which==0
                    val intent=if(waitingCamera)Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply{
                        putExtra(MediaStore.EXTRA_OUTPUT,capture)
                        clipData=ClipData.newRawUri("image",capture)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                    }else Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE)
                    runCatching{startActivityForResult(intent,10)}.onFailure{toast("无法打开相机或相册")}
                }.show()
            },0,46,1f)
            if(data!=null)photos.put(button("移除",red,white){draftPhoto=null;photoCache.delete();renderPhoto()},wrap)
        }
        box.put(photos,top=12);renderPhoto()
        val submit=button("完成",white,green){}
        submit.setOnClickListener{
            if(!submit.isEnabled || page!="draft" || dialog!==sheet)return@setOnClickListener
            if(!manual && SystemClock.elapsedRealtime()-draftStamp>=45000){
                draft=fix?.takeIf{fresh()}
                draftStamp=fixTime
            }
            val position=draft
            if(position==null){
                locate();toast("正在获取位置，定位成功后请再点完成");return@setOnClickListener
            }
            val record=position.copy(id=UUID.randomUUID().toString(),time=System.currentTimeMillis(),
                vehicle=draftVehicle,memo=draftNote.trim(),photo=draftPhoto!=null)
            if(runCatching{db.save(record,draftPhoto)}.isFailure){toast("保存失败，请检查存储空间");return@setOnClickListener}
            savedAt=SystemClock.elapsedRealtime();submit.isEnabled=false
            selectCar(draftVehicle)
            sheet.dismiss();discardDraft();toast("已记录停车位置")
        }
        box.put(row().apply{
            put(button("取消",muted,paper){sheet.cancel()},0,50,1f);gap()
            put(submit,0,50,1.5f)
        },top=19)
        updateDraft={
            adjustButton.text=when{
                manual->"已修正位置  ·  再次调整"
                draft==null && map==null->if(refreshing)"正在定位…" else "点此重新定位"
                draftPrecision>50f->"精度约 ${ceil(draftPrecision).toInt()} 米 · 修正位置"
                else->"在地图上修正位置"
            }
            if(draftPhoto!=null && photos.childCount==1)renderPhoto()
            else if(draftPhoto!=null && photos.childCount>1 && photos.tag!==draftPhoto){renderPhoto()}
            photos.tag=draftPhoto
        }
        adjustButton.setOnClickListener{
            when{
                draft==null && map==null->locate()
                map==null->toast("请先在「地图与定位」启用高德地图")
                else->{updateDraft=null;sheet.dismiss();dialog=null;adjust()}
            }
        }
        updateDraft?.invoke()
        sheet.setContentView(ScrollView(this).apply{addView(box);isFillViewport=false})
        sheet.setCanceledOnTouchOutside(true)
        sheet.setOnCancelListener{if(dialog===sheet)discardDraft()}
        sheet.window?.apply{
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setDimAmount(.32f)
            setGravity(Gravity.BOTTOM)
            attributes=attributes.apply{y=dp(16)}
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        sheet.show()
        sheet.window?.setLayout(minOf(resources.displayMetrics.widthPixels-dp(32),dp(430)),wrap)
    }
    private inner class ParkingPin:View(this@MainActivity){
        fun tip()=android.graphics.Point(width/2,height/2)
        override fun onDraw(c:Canvas){
            val anchor=tip()
            drawPin(c,carPin,anchor.x.toFloat(),anchor.y.toFloat())
        }
    }
    private fun centerDraft(){
        if(!needAdjustCenter || page!="adjust" || !ready || adjustTarget?.isLaidOut!=true)return
        val start=draft?:fix
        if(start==null){needAdjustCenter=false;requestAddress();return}
        map?.moveCamera(CameraUpdateFactory.newLatLngZoom(point(start),18f))
        needAdjustCenter=false;requestAddress()
    }
    private fun adjust(){
        page="adjust";menuButton.visibility=View.GONE;card.removeAllViews();card.pad(16)
        drawMarkers()
        val target=ParkingPin().apply{contentDescription="停车位置图钉"}
        adjustTarget=target;needAdjustCenter=true
        mapBox.addView(target,FrameLayout.LayoutParams(match,match))
        adjustAddress=txt("拖动地图，让图钉尖端对准停车位置",15,ink,true).apply{maxLines=1;ellipsize=TextUtils.TruncateAt.END}
        card.put(adjustAddress!!)
        requestAddress()
        card.put(row().apply{
            put(button("取消",green,mint){finishAdjust()},0,48,1f);gap()
            put(button("确认位置",white,green){
                val center=if(ready && !needAdjustCenter)map?.projection?.fromScreenLocation(target.tip()) else null
                if(center==null){toast("地图还在加载，请稍后重试");return@button}
                val corrected=Spot(lat=center.latitude,lon=center.longitude,gps=false)
                val resolved=addressAt?.takeIf{(metres(it,corrected)?:100f)<3f}
                draft=corrected.copy(title=resolved?.title.orEmpty(),address=resolved?.address.orEmpty())
                manual=true;finishAdjust()
            },0,48,1f)
        },top=12)
        target.addOnLayoutChangeListener{_,_,_,_,_,_,_,_,_->centerDraft()}
        mapBox.post{centerDraft()}
    }
    private fun finishAdjust(){
        adjustTarget?.let{mapBox.removeView(it)}
        adjustTarget=null;needAdjustCenter=false;adjustOnFix=false
        handler.removeCallbacks(resolveAddress);addressRequest++;addressAt=null;adjustAddress=null
        home();showDraft()
    }
    fun glyph(type:Int)=object:View(this){
        val p=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=if(type==0)ink else green;style=Paint.Style.STROKE
            strokeWidth=dp(2).toFloat();strokeCap=Paint.Cap.ROUND;strokeJoin=Paint.Join.ROUND}
        override fun onDraw(c:Canvas){
            c.translate(width*.5f,height*.5f)
            val scale=resources.displayMetrics.density
            c.scale(scale,scale);p.strokeWidth=2f
            fun line(x:Float,y:Float,x1:Float,y1:Float)=c.drawLine(x,y,x1,y1,p)
            fun wheel(x:Float,y:Float=6f,r:Float=2.3f)=c.drawCircle(x,y,r,p)
            fun body(vararg coords:Int){
                val path=Path()
                path.moveTo(coords[0].toFloat(),coords[1].toFloat())
                for(i in 2 until coords.size step 2)path.lineTo(coords[i].toFloat(),coords[i+1].toFloat())
                c.drawPath(path,p)
            }
            when(type){
                0->{for(y in listOf(-6f,0f,6f))line(-9f,y,9f,y)}
                1->{c.drawArc(-9f,-9f,9f,9f,180f,330f,false,p);line(0f,-5f,0f,0f);line(0f,0f,4f,2f)
                    line(-9f,0f,-11f,-4f);line(-9f,0f,-5f,-2f)}
                2->{c.drawCircle(0f,0f,8f,p);c.drawCircle(0f,0f,2.4f,p)
                    repeat(4){line(0f,-8f,0f,-11f);c.rotate(90f)}}
                4->{c.drawCircle(0f,0f,8.5f,p)
                    repeat(4){line(0f,-8.5f,0f,-12f);c.rotate(90f)}
                    p.style=Paint.Style.FILL;c.drawCircle(0f,0f,3.4f,p);p.style=Paint.Style.STROKE}
                5->{
                    c.drawRoundRect(-10f,-3f,10f,7f,2.5f,2.5f,p)
                    line(-9f,-3f,-6f,-9f);line(-6f,-9f,6f,-9f);line(6f,-9f,9f,-3f)
                    line(-7f,7f,-7f,10f);line(7f,7f,7f,10f)
                    line(-6f,2f,-4f,2f);line(4f,2f,6f,2f)
                }
                6->{
                    c.drawRoundRect(-11f,-6f,11f,6f,3f,3f,p)
                    line(-10f,0f,10f,0f);line(-2f,-6f,-2f,0f)
                    line(-7f,6f,-7f,9f);line(7f,6f,7f,9f)
                    line(-7f,3f,-5f,3f);line(5f,3f,7f,3f)
                }
                7->{
                    c.drawCircle(-7f,5f,3.5f,p);c.drawCircle(8f,5f,3.5f,p)
                    line(-7f,4f,-4f,-2f);line(-4f,-2f,-7f,-6f);line(-7f,-6f,-2f,-6f)
                    line(-4f,-2f,5f,-2f);line(5f,-2f,8f,5f);line(5f,-2f,3f,-8f);line(3f,-8f,0f,-8f)
                }
                8->{ // Sedan
                    body(-9,5,-11,4,-11,0,-7,-1,-4,-5,2,-5,6,-1,10,0,11,5,9,5)
                    body(-7,-1,6,-1);body(0,-5,0,-1);body(-4,5,4,5)
                    wheel(-6.5f);wheel(6.5f)
                }
                9->{ // SUV
                    body(-9,5,-11,4,-11,-4,-9,-7,3,-7,6,-2,10,-1,11,5,9,5)
                    body(-8,-2,6,-2);body(-3,-7,-3,-2);body(-4,5,4,5);body(-7,-10,1,-10)
                    wheel(-6.5f);wheel(6.5f)
                }
                10->{ // Pickup
                    body(-9,5,-11,5,-11,-2,-3,-2,-3,-7,2,-7,5,-2,11,0,11,5,9,5)
                    body(-3,-2,5,-2);body(-4,5,4,5)
                    wheel(-6.5f);wheel(6.5f)
                }
                11->{ // Van
                    body(-9,5,-11,5,-11,-6,-9,-8,6,-8,10,-2,11,5,9,5)
                    body(-8,-1,10,-1);body(-3,-7,-3,-1);body(3,-7,3,-1);body(-4,5,4,5)
                    wheel(-6.5f);wheel(6.5f)
                }
                12->{ // Truck
                    c.drawRect(-11f,-8f,2f,4f,p);body(2,-4,7,-4,11,0,11,4,2,4)
                    wheel(-6f,6.5f);wheel(7f,6.5f)
                }
                13->{ // Camper
                    body(-9,5,-11,5,-11,-8,9,-8,9,-4,4,-4,4,5,-4,5)
                    body(4,-3,8,-3,11,1,11,5,9,5)
                    c.drawRect(-8f,-5f,-2f,0f,p)
                    wheel(-6.5f);wheel(6.5f)
                }
                14->{ // Motorcycle
                    wheel(-7.5f,5f,3.5f);wheel(7.5f,5f,3.5f)
                    body(-8,5,-3,0,0,-3,4,-3,0,5,-8,5);body(-11,-3,-5,0,-3,0)
                    body(8,5,3,-8,0,-8);body(4,-5,7,-5)
                }
                15->{ // Bicycle
                    p.strokeWidth=1.65f
                    wheel(-7.5f,5f,4f);wheel(7.5f,5f,4f)
                    body(-8,5,-3,-3,5,-3,-1,5,-8,5);body(-1,5,-4,-7);body(-6,-7,-2,-7)
                    body(8,5,4,-8,7,-8)
                }
                16->{ // Bus
                    c.drawRoundRect(-9f,-11f,9f,8f,3f,3f,p)
                    body(-9,1,9,1);body(-9,-6,9,-6);body(-6,8,-6,10);body(6,8,6,10)
                    body(-6,4,-4,4);body(4,4,6,4)
                }
                3->{line(0f,-10f,0f,3f);line(-4f,-1f,0f,3f);line(4f,-1f,0f,3f)
                    c.drawPath(Path().apply{moveTo(-9f,3f);lineTo(-9f,9f);lineTo(9f,9f);lineTo(9f,3f)},p)}
            }
        }
    }
    fun menu(){
        if(page!="home")return
        page="menu"
        val scrim=FrameLayout(this).apply{
            setBackgroundColor(0x55102926)
            setOnClickListener{closeLayer();page="home"}
        }
        val panel=col().apply{
            isClickable=true;pad(20,28)
            background=bg(white,0).apply{cornerRadii=floatArrayOf(0f,0f,52f,52f,52f,52f,0f,0f)}
            put(row().apply{
                put(ImageView(this@MainActivity).apply{setImageDrawable(applicationInfo.loadIcon(packageManager))},48,48)
                gap(13);put(col().apply{
                    put(txt("停哪啦",21,ink,true));put(txt(if(key.isEmpty())"系统定位" else "高德地图",13,muted),top=3)
                })
            })
            gap(28)
            put(View(this@MainActivity).apply{setBackgroundColor(0xffe8efee.toInt())},match,1)
            gap(16)
            fun item(kind:Int,title:String,action:()->Unit){
                put(row().apply{
                    pad(4,10);put(glyph(kind),30,30);gap(14);put(txt(title,16,ink,true),0,wrap,1f)
                    put(txt("›",24,muted),wrap)
                    setOnClickListener{action()}
                },match,58)
            }
            item(5,"车辆管理"){manageCars()}
            item(1,"停车历史"){history()}
            item(2,"地图与定位"){settings()}
            item(3,"备份与恢复"){settings(true)}
            put(Space(this@MainActivity),match,0,1f)
            put(col().apply{
                background=bg(mint,14);pad(12,12)
                put(txt("停哪啦（TingNaLa） · © 2026 wh7788a",12,ink,true))
                put(txt("https://github.com/wh7788a/TingNaLa",12,green),top=3)
                put(txt("仅限个人非商业使用 · 查看许可  ›",13,green,true),top=9)
                setOnClickListener{showLicense()}
            })
            put(txt("仅保存在本机    ·    v1.1.2",12,muted),top=12)
        }
        val width=minOf(dp(300),(root.width*.81).toInt())
        scrim.addView(panel,FrameLayout.LayoutParams(width,match))
        root.addView(scrim,FrameLayout.LayoutParams(match,match))
        panel.translationX=-width.toFloat()
        panel.animate().translationX(0f).setDuration(190).start()
    }
    private fun showLicense(){
        page="license"
        val content=overlay("使用许可与来源"){home();menu()}
        val notice=assets.open("tingnala/LICENSE.txt").bufferedReader(Charsets.UTF_8).use{it.readText()}
        content.put(col().apply{
            background=bg(white,20);pad(17)
            put(txt(notice,14,ink).apply{setLineSpacing(0f,1.23f);setTextIsSelectable(true)})
        })
        content.put(button("复制项目链接",white,green){
            getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(
                ClipData.newPlainText("停哪啦","https://github.com/wh7788a/TingNaLa"))
            toast("已复制项目链接")
        },top=12)
    }
    fun settings(backup:Boolean=false){
        page="settings"
        val content=overlay(if(backup)"备份与恢复" else "地图与定位"){home()}
        if(!backup)content.put(col().apply{
            background=bg(white,20);pad(17)
            put(txt("定位方式",18,ink,true))
            put(txt(if(key.isBlank())"当前使用系统定位 · 不消耗高德 Key 配额" else "已启用个人高德 Key",14,green,true),top=8)
            put(txt("默认使用系统定位，首页显示相对方位。填入自己的高德 Android Key 可启用地图与地址识别。Key 仅保存在此设备，不随备份导出。",13,muted),top=10)
            val input=field("",if(key.isBlank())"粘贴个人 Android Key" else "已设置，粘贴可更换",64).apply{
                inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                importantForAutofill=View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
                isSaveEnabled=false
            }
            put(input,top=12)
            put(button("启用高德地图",white,green){
                val value=input.text.toString().trim()
                if(!Regex("[a-zA-Z0-9]{32}").matches(value)){toast("请填写 32 位 Android Key");return@button}
                confirm("使用高德地图和定位服务","启用后，高德地图和定位 SDK 会联网处理当前位置、手动选取的位置、设备及网络信息，以显示地图、定位并获取地址。停车备注和照片不发送给高德。请先阅读高德隐私政策。","同意并启用"){
                    prefs.edit().putString("map",value).apply();recreate()
                }
            },top=9)
            if(key.isNotBlank())put(button("清除 Key，切换到系统定位",red,white){
                confirm("切回系统定位？","将清除本机保存的 Key，停车记录不变。","确认"){
                    prefs.edit().remove("map").apply();recreate()
                }
            },top=5)
            put(button("查看高德隐私政策"){privacy()})
            put(txt("申请 Key 时选择 Android 平台，使用以下信息",13,muted),top=8)
            for((label,value) in listOf("包名" to packageName,"发布版 SHA1" to "56:28:76:F9:14:51:A8:DC:3F:3C:95:0A:84:BD:D5:1E:C9:B1:19:D1")){
                put(txt("$label · 点按复制\n$value",13,green,true).apply{
                    pad(0,8);setOnClickListener{
                        getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(label,value))
                        toast("已复制$label")
                    }
                })
            }
        })
        if(backup)content.put(col().apply{
            background=bg(white,20);pad(17)
            put(txt("本机数据",18,ink,true))
            put(txt("卸载应用会清空记录。备份包含位置、备注和照片，未加密，请妥善保管。导入会保留已有记录并跳过重复项。",13,muted),top=9)
            put(row().apply{
                put(button("导出备份",green,mint){
                    openDoc(Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/octet-stream")
                        .putExtra(Intent.EXTRA_TITLE,"停哪啦-"+format(System.currentTimeMillis(),"yyyyMMdd-HHmm")+".parking"),20)
                },0,47,1f);gap()
                put(button("导入备份",green,mint){openDoc(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*"),21)},0,47,1f)
            },top=14)
        },top=15)
        content.put(txt("停哪啦  1.1.2   ·   仅在使用时定位",12,muted).apply{gravity=Gravity.CENTER},top=22)
        content.gap(20)
    }
    fun openDoc(intent:Intent,code:Int){
        runCatching{startActivityForResult(intent.addCategory(Intent.CATEGORY_OPENABLE),code)}
            .onFailure{toast("无法打开文件管理器")}
    }
    override fun onActivityResult(code:Int,result:Int,data:Intent?){
        super.onActivityResult(code,result,data)
        val tmp=File(cacheDir,"capture.jpg")
        if(result!=RESULT_OK){if(code==10)tmp.delete();return}
        val uri=data?.data
        val camera=code==10&&waitingCamera
        if(code==10 && page!="draft")return
        if(camera)revokeUriPermission(capture,Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        if(!camera&&uri==null)return
        val progress=ProgressDialog.show(this,"",if(code==10)"正在处理照片…" else "正在处理备份…",true,false)
        Thread{
            var picture:ByteArray?=null
            val msg=try{
                when(code){
                    10->{
                        val bytes=compressPhoto{if(camera)tmp.inputStream() else contentResolver.openInputStream(uri!!)!!}
                        picture=bytes
                        ""
                    }
                    20->"已导出 ${contentResolver.openOutputStream(uri!!,"wt")!!.use{db.export(it)}} 条记录"
                    else->"已新增 ${contentResolver.openInputStream(uri!!)!!.use{db.restore(it)}} 条记录"
                }
            }catch(e:Exception){if(code==10)"无法读取照片，请重试" else "操作失败，请检查文件或存储空间"}
            finally{if(camera)tmp.delete()}
            runOnUiThread{
                if(!isDestroyed){
                    progress.dismiss()
                    if(msg.isNotEmpty())toast(msg)
                    if(code==10 && page=="draft" && picture!=null){
                        draftPhoto=picture;updateDraft?.invoke()
                    }
                }
            }
        }.start()
    }
    override fun onBackPressed(){
        when(page){
            "adjust"->finishAdjust()
            "license"->{home();menu()}
            "menu"->{closeLayer();page="home"}
            "home"->super.onBackPressed()
            "detail"->overview()
            "past"->{home();history()}
            else->home()
        }
    }
}
