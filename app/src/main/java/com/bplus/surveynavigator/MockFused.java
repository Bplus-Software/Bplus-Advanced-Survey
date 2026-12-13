// B+ Advanced Survey - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.content.Context;
import android.location.Location;
import android.os.Handler;
import android.os.Looper;
import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.common.GoogleApiAvailability;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.FusedLocationProviderClient;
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
    private final FusedLocationProviderClient client;
    MockFused(Context context){client=LocationServices.getFusedLocationProviderClient(context);}
    static void recover(Context c,Result result){
        try{new MockFused(c).mode(false,result);}catch(RuntimeException denied){result.done(false);}
    }
    void mode(boolean enabled,Result result){
        try{complete(client.setMockMode(enabled),result);}catch(RuntimeException denied){result.done(false);}
    }
    void fix(Location l,Result result){
        try{complete(client.setMockLocation(l),result);}catch(RuntimeException denied){result.done(false);}
    }
    private static void complete(Task<Void> task,Result result){
        task.addOnCompleteListener((Runnable r)->MAIN.post(r),done->result.done(done.isSuccessful()));
    }
}
