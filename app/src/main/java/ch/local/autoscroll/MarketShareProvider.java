package ch.local.autoscroll;
import android.content.*;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;
import java.util.*;

public final class MarketShareProvider extends ContentProvider {
    static final class Prepared {final Uri uri;final Set<String> ids;final String title;Prepared(Uri uri,Set<String> ids,String title){this.uri=uri;this.ids=ids;this.title=title;}}
    static Prepared prepare(Context c,String scope)throws Exception{
        File dir=new File(c.getCacheDir(),"market_share");if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Cache indisponible");
        File[] existing=dir.listFiles();if(existing!=null)for(File f:existing)if(f.isFile()&&System.currentTimeMillis()-f.lastModified()>7L*24*3600*1000)f.delete();
        long at=System.currentTimeMillis();String uuid=UUID.randomUUID().toString(),ref=uuid.substring(0,6).toUpperCase(Locale.ROOT),title=MarketTimeline.analysisTitle(at,ref);
        String name="Ricardo_"+MarketTimeline.filenameDate(at)+"_"+uuid+".json";
        File f=new File(dir,name);
        Set<String> ids;try(OutputStream out=new FileOutputStream(f)){ids=MarketReview.export(c,out,scope,at,ref); }
        catch(Exception e){f.delete();throw e;}
        MarketTimeline.exported(c,"prepared",scope,ids,title);return new Prepared(Uri.parse("content://"+c.getPackageName()+".marketshare/"+name),ids,title);
    }
    private File file(Uri uri)throws FileNotFoundException{
        if(!"content".equals(uri.getScheme())||!(getContext().getPackageName()+".marketshare").equals(uri.getAuthority())||uri.getPathSegments().size()!=1)throw new FileNotFoundException();
        String name=uri.getLastPathSegment();if(name==null||!name.matches("Ricardo_(?:[0-9]{8}_[0-9]{4}_)?[a-f0-9-]{36}\\.json"))throw new FileNotFoundException();
        File f=new File(new File(getContext().getCacheDir(),"market_share"),name);if(!f.isFile())throw new FileNotFoundException();return f;
    }
    @Override public boolean onCreate(){return true;}
    @Override public String getType(Uri uri){return "application/json";}
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        if(!"r".equals(mode))throw new FileNotFoundException("Read only");return ParcelFileDescriptor.open(file(uri),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String sort){
        File f;try{f=file(uri);}catch(FileNotFoundException e){return null;}
        String[] cols=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;
        MatrixCursor cursor=new MatrixCursor(cols);Object[] data=new Object[cols.length];
        for(int i=0;i<cols.length;i++){if(OpenableColumns.DISPLAY_NAME.equals(cols[i]))data[i]=f.getName().matches("Ricardo_[0-9]{8}_[0-9]{4}_[a-f0-9-]{36}\\.json")?f.getName().substring(0,28)+".json":f.getName();else if(OpenableColumns.SIZE.equals(cols[i]))data[i]=f.length();}
        cursor.addRow(data);return cursor;
    }
    @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
    @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
