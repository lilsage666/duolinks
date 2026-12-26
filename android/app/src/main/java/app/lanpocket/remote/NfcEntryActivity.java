package app.lanpocket.remote;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
/** External entry may only open the existing UI. No extra from the tag is propagated. */
public final class NfcEntryActivity extends Activity{
 @Override protected void onStart(){super.onStart();AppVisibility.start(this);}
 @Override protected void onStop(){AppVisibility.stop(this);super.onStop();}

 @Override public void onCreate(Bundle b){super.onCreate(b);if(NfcLaunchTag.validLaunch(getIntent()))startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP));finish();}
}
