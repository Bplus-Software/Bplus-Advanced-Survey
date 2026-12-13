// B+ Advanced Survey - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.content.Context;
import android.location.Location;
import android.os.Handler;
import android.os.Looper;
import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.common.GoogleApiAvailability;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.tasks.Task;

/** Supported Play services test API. No settings changes and no real-fix collection. */
final class MockFused {
    enum Availability { ABSENT, READY, UNAVAILABLE }
    interface Result { void done(boolean success); }
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    static Availability availability(Context c) {
        int status=GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(c);
        if(status==ConnectionResult.SUCCESS)return Availability.READY;
        return status==ConnectionResult.SERVICE_MISSING?Availability.ABSENT:Availability.UNAVAILABLE;
    }
    static void mode(Context c,boolean enabled,Result result) {
        try { complete(LocationServices.getFusedLocationProviderClient(c).setMockMode(enabled),result); }
        catch(RuntimeException denied){ result.done(false); }
    }
    static void fix(Context c,Location l,Result result) {
        try { complete(LocationServices.getFusedLocationProviderClient(c).setMockLocation(l),result); }
        catch(RuntimeException denied){ result.done(false); }
    }
    private static void complete(Task<Void> task,Result result){
        task.addOnCompleteListener((Runnable r)->MAIN.post(r),done->result.done(done.isSuccessful()));
    }
}
