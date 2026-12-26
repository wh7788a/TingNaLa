// 停哪啦（TingNaLa） · © 2026 wh7788a · https://github.com/wh7788a/TingNaLa
// 仅限个人非商业使用，须保留并显示来源。详见 LICENSE。
package com.wanghua.parking

import android.content.*
import android.database.Cursor
import android.database.sqlite.*
import android.graphics.*
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Base64
import org.json.JSONObject
import java.io.*
import java.util.*
import java.util.zip.*

// Persisted by index. Keep existing indices stable when adding types.
val vehicleTypes=listOf("汽车","商务车","电动车","轿车","SUV","皮卡","面包车","货车","房车","摩托车","自行车","客车")

data class Vehicle(val id:String=UUID.randomUUID().toString(),val name:String,val plate:String="",val icon:Int=0,val archived:Boolean=false)
data class Spot(
    val id:String=UUID.randomUUID().toString(), val time:Long=System.currentTimeMillis(),
    val lat:Double, val lon:Double, val gps:Boolean, val title:String="", val address:String="",
    val floor:String="", val space:String="", val memo:String="", val photo:Boolean=false,
    val vehicle:String=""
) {
    fun info()=listOf(floor,space,memo).filter{it.isNotBlank()}.joinToString(" · ")
    fun coord()=String.format(Locale.US,"%.6f, %.6f",lat,lon)
    fun label()=title.ifBlank{address.ifBlank{"停车位置"}}
    fun route()="amapuri://route/plan/?sourceApplication=com.wanghua.parking&dlat=$lat&dlon=$lon&dname="+
        Uri.encode("停车位置")+"&dev="+(if(gps)1 else 0)+"&t=2"
}

class Store(c:Context):SQLiteOpenHelper(c,"parking.sqlite",null,3){
    override fun onConfigure(db:SQLiteDatabase){db.setForeignKeyConstraintsEnabled(true)}
    override fun onCreate(db:SQLiteDatabase){
        db.execSQL("CREATE TABLE spots(id TEXT PRIMARY KEY,ts INTEGER,lat REAL,lon REAL,gps INTEGER,title TEXT,address TEXT,floor TEXT,space TEXT,memo TEXT,picture BLOB)")
        db.execSQL("CREATE INDEX by_time ON spots(ts DESC)")
        addVehicles(db)
        addDetails(db)
    }
    private fun addVehicles(db:SQLiteDatabase){
        db.execSQL("CREATE TABLE vehicles(id TEXT PRIMARY KEY,name TEXT NOT NULL COLLATE NOCASE UNIQUE)")
        val initial=Vehicle(name="我的车")
        db.execSQL("INSERT INTO vehicles VALUES(?,?)",arrayOf(initial.id,initial.name))
        db.execSQL("ALTER TABLE spots ADD COLUMN vehicle TEXT REFERENCES vehicles(id)")
        db.execSQL("UPDATE spots SET vehicle=?",arrayOf(initial.id))
        db.execSQL("CREATE INDEX by_vehicle ON spots(vehicle,ts DESC)")
    }
    private fun addDetails(db:SQLiteDatabase){
        db.execSQL("ALTER TABLE vehicles ADD COLUMN plate TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE vehicles ADD COLUMN icon INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE vehicles ADD COLUMN archived INTEGER NOT NULL DEFAULT 0")
    }
    override fun onUpgrade(db:SQLiteDatabase,old:Int,new:Int){
        if(old<2)addVehicles(db)
        if(old<3)addDetails(db)
    }
    fun vehicles(all:Boolean=false):List<Vehicle>{
        val where=if(all)"" else " WHERE archived=0"
        return readableDatabase.rawQuery("SELECT id,name,plate,icon,archived FROM vehicles$where ORDER BY archived,rowid",null).use{c->
            val result=mutableListOf<Vehicle>()
            while(c.moveToNext())result.add(Vehicle(c.getString(0),c.getString(1),c.getString(2),c.getInt(3),c.getInt(4)!=0))
            result
        }
    }
    fun overview()=vehicles().mapNotNull{v->read(true,vehicle=v.id).firstOrNull()?.let{v to it}}
        .sortedByDescending{it.second.time}
    fun putVehicle(v:Vehicle){
        require(v.name.isNotBlank() && v.name.length<=24 && v.plate.length<=16 && v.icon in vehicleTypes.indices)
        val values=ContentValues().apply{put("name",v.name);put("id",v.id);put("plate",v.plate);put("icon",v.icon);put("archived",v.archived)}
        val db=writableDatabase
        if(v.archived)require(vehicles().any{it.id!=v.id})
        if(db.update("vehicles",values,"id=?",arrayOf(v.id))==0)db.insertOrThrow("vehicles",null,values)
    }
    fun countFor(id:String)=readableDatabase.rawQuery("SELECT COUNT(*) FROM spots WHERE vehicle=?",arrayOf(id)).use{it.moveToFirst();it.getInt(0)}
    fun removeVehicle(v:Vehicle):Boolean{
        return writableDatabase.delete("vehicles","id=? AND EXISTS(SELECT 1 FROM vehicles v WHERE v.archived=0 AND v.id<>?) AND NOT EXISTS(SELECT 1 FROM spots WHERE vehicle=?)",arrayOf(v.id,v.id,v.id))==1
    }
    fun save(s:Spot, picture:ByteArray?=null,replacePhoto:Boolean=false,merge:Boolean=false):Boolean{
        val values=ContentValues().apply{
            put("vehicle",s.vehicle)
            put("id",s.id); put("ts",s.time); put("lat",s.lat); put("lon",s.lon); put("gps",s.gps)
            put("title",s.title); put("address",s.address); put("floor",s.floor); put("space",s.space); put("memo",s.memo)
            if(picture!=null) put("picture",picture) else if(replacePhoto) putNull("picture")
        }
        val db=writableDatabase
        if(merge){
            if(db.rawQuery("SELECT 1 FROM spots WHERE id=?",arrayOf(s.id)).use{it.moveToFirst()}) return false
        }else if(db.update("spots",values,"id=?",arrayOf(s.id))>0) return true
        db.insertOrThrow("spots",null,values)
        return true
    }
    fun read(latest:Boolean=false,query:String="",vehicle:String=""):List<Spot>{
        val sql="SELECT id,ts,lat,lon,gps,title,address,floor,space,memo,picture IS NOT NULL,vehicle FROM spots "+
            "WHERE (?='' OR vehicle=?) AND (?='' OR instr(lower(title||' '||address||' '||floor||' '||space||' '||memo),lower(?))>0 "+
            "OR vehicle IN (SELECT id FROM vehicles WHERE instr(lower(plate),lower(?))>0)) "+
            "ORDER BY ts DESC,rowid DESC"+if(latest)" LIMIT 1" else ""
        val result=mutableListOf<Spot>()
        readableDatabase.rawQuery(sql,arrayOf(vehicle,vehicle,query,query,query)).use{c->
            while(c.moveToNext())result.add(Spot(c.getString(0),c.getLong(1),c.getDouble(2),c.getDouble(3),
                c.getInt(4)!=0,c.getString(5),c.getString(6),c.getString(7),c.getString(8),c.getString(9),c.getInt(10)!=0,c.getString(11)))
        }
        return result
    }
    fun photo(id:String):ByteArray?=readableDatabase.rawQuery("SELECT picture FROM spots WHERE id=?",arrayOf(id))
        .use{if(it.moveToFirst()&&!it.isNull(0)) it.getBlob(0) else null}
    fun remove(id:String){writableDatabase.delete("spots","id=?",arrayOf(id))}
    fun export(out:OutputStream):Int{
        val list=read().asReversed()
        GZIPOutputStream(out).bufferedWriter().use{w->
            w.appendLine("WANGHUA-PARKING/2")
            for(v in vehicles(true))w.appendLine(JSONObject().put("carId",v.id).put("name",v.name)
                .put("plate",v.plate).put("icon",v.icon).put("archived",v.archived).toString())
            for(s in list){
                val item=JSONObject().put("id",s.id).put("ts",s.time).put("lat",s.lat).put("lon",s.lon)
                    .put("gps",s.gps).put("title",s.title).put("address",s.address).put("floor",s.floor)
                    .put("space",s.space).put("memo",s.memo).put("vehicle",s.vehicle)
                photo(s.id)?.let{item.put("photo",Base64.encodeToString(it,Base64.NO_WRAP))}
                w.appendLine(item.toString())
            }
        }
        return list.size
    }
    fun restore(input:InputStream):Int{
        val db=writableDatabase
        var added=0
        db.beginTransaction()
        try{
            GZIPInputStream(input).buffered().use{stream->
                fun next():String?{
                    val buf=ByteArrayOutputStream()
                    while(true){
                        val b=stream.read()
                        if(b<0){require(buf.size()==0);return null}
                        if(b==10)return buf.toString("UTF-8")
                        require(buf.size()<1400000)
                        buf.write(b)
                    }
                }
                val header=next()
                require(header=="WANGHUA-PARKING/1" || header=="WANGHUA-PARKING/2")
                val local=vehicles(true).toMutableList()
                val legacy=local.first().id
                val ids=mutableMapOf<String,String>()
                val emptyInitial=local.size==1 && local.first().name=="我的车" && local.first().plate.isEmpty() && local.first().icon==0 && read(true).isEmpty()
                while(true){
                    val j=JSONObject(next()?:break)
                    fun value(key:String)=j.getString(key).also{require(it.length<=1000)}
                    if(header=="WANGHUA-PARKING/2" && j.has("carId")){
                        val id=UUID.fromString(value("carId")).toString()
                        val name=value("name").trim()
                        val incoming=Vehicle(id,name,j.optString("plate",""),j.optInt("icon",0),j.optBoolean("archived",false))
                        val v=local.firstOrNull{it.id==id}?:run{
                            val same=local.firstOrNull{it.name.equals(name,true)}
                            when{
                                same==null->incoming.also{putVehicle(it);local.add(it)}
                                emptyInitial && same.id==legacy && legacy !in ids.values->{
                                    if(incoming.archived && vehicles().size==1)error("invalid archive")
                                    db.execSQL("UPDATE vehicles SET id=? WHERE id=?",arrayOf(incoming.id,legacy))
                                    incoming.also{putVehicle(it);local.remove(same);local.add(it)}
                                }
                                else->{
                                    var index=2
                                    var label=name.take(18)+" ($index)"
                                    while(local.any{it.name.equals(label,true)}){
                                        index++;label=name.take(18)+" ($index)"
                                    }
                                    incoming.copy(name=label).also{putVehicle(it);local.add(it)}
                                }
                            }
                        }
                        ids[id]=v.id
                        continue
                    }
                    val vehicle=if(header=="WANGHUA-PARKING/1")legacy else ids.getValue(value("vehicle"))
                    val s=Spot(UUID.fromString(value("id")).toString(),j.getLong("ts"),j.getDouble("lat"),j.getDouble("lon"),
                        j.getBoolean("gps"),value("title"),value("address"),value("floor"),value("space"),value("memo"),vehicle=vehicle)
                    require(s.lat in -90.0..90.0 && s.lon in -180.0..180.0 && s.time in 1..253402300799000L)
                    val pic=if(j.has("photo"))Base64.decode(j.getString("photo"),Base64.NO_WRAP) else null
                    if(pic!=null){
                        val opts=BitmapFactory.Options().apply{inJustDecodeBounds=true}
                        BitmapFactory.decodeByteArray(pic,0,pic.size,opts)
                        require(pic.size<=900000 && opts.outWidth in 1..2048 && opts.outHeight in 1..2048 && opts.outMimeType=="image/jpeg")
                    }
                    if(save(s,pic,merge=true))added++
                }
                if(emptyInitial && ids.isNotEmpty() && legacy !in ids.values)local.firstOrNull{it.id==legacy}?.let{removeVehicle(it)}
            }
            db.setTransactionSuccessful()
        }finally{db.endTransaction()}
        return added
    }
}

// Only the temporary camera output can be accessed using a one-time URI grant.
class CaptureProvider:ContentProvider(){
    override fun onCreate()=true
    override fun getType(uri:Uri)="image/jpeg"
    override fun query(u:Uri,p:Array<out String>?,s:String?,a:Array<out String>?,o:String?):Cursor?=null
    override fun insert(u:Uri,v:ContentValues?):Uri?=null
    override fun update(u:Uri,v:ContentValues?,s:String?,a:Array<out String>?)=0
    override fun delete(u:Uri,s:String?,a:Array<out String>?)=0
    override fun openFile(uri:Uri,mode:String):ParcelFileDescriptor{
        require(uri.path=="/capture.jpg")
        return ParcelFileDescriptor.open(File(context!!.cacheDir,"capture.jpg"),ParcelFileDescriptor.parseMode(mode))
    }
}
fun compressPhoto(open:()->InputStream):ByteArray{
    val exif=runCatching{open().use{android.media.ExifInterface(it).getAttributeInt("Orientation",1)}}.getOrDefault(1)
    val opts=BitmapFactory.Options().apply{inJustDecodeBounds=true}
    open().use{BitmapFactory.decodeStream(it,null,opts)}
    require(opts.outWidth>0 && opts.outHeight>0)
    opts.inJustDecodeBounds=false;opts.inSampleSize=1
    while(maxOf(opts.outWidth,opts.outHeight).toLong()>2000L*opts.inSampleSize)opts.inSampleSize*=2
    val raw=open().use{BitmapFactory.decodeStream(it,null,opts)}?:error("无法读取照片")
    val angle=when(exif){6,5->90f;3,4->180f;8,7->270f;else->0f}
    var bm=Bitmap.createBitmap(raw,0,0,raw.width,raw.height,Matrix().apply{
        setRotate(angle);if(exif in listOf(2,4,5,7))postScale(-1f,1f)
    },true)
    while(true){
        val bytes=ByteArrayOutputStream().also{bm.compress(Bitmap.CompressFormat.JPEG,84,it)}.toByteArray()
        if(bytes.size<=900000)return bytes
        bm=Bitmap.createScaledBitmap(bm,bm.width*3/4,bm.height*3/4,true)
    }
}
