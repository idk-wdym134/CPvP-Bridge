package dev.hafiz.rpc.companion;

import android.app.Application;

public final class CompanionApplication extends Application {
    @Override public void onCreate(){
        super.onCreate();
        DiagnosticLog.init(this);
    }
}
