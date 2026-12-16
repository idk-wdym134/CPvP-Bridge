package dev.hafiz.rpc.companion;

import android.content.Context;
import android.view.View;
import android.view.Window;
import androidx.browser.customtabs.CustomTabsClient;
import androidx.browser.customtabs.CustomTabsIntent;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import java.util.List;
import java.lang.reflect.Modifier;

/** Verify the SDK's authentication API linkage before it launches another Activity. */
final class OAuthApiCheck {
    private OAuthApiCheck() {}
    static void verify() throws ReflectiveOperationException {
        DiagnosticLog.note("OAuth AndroidX API preflight: Core 1.13.1 / Browser 1.8.0 declared");
        require(WindowCompat.class,"setDecorFitsSystemWindows",void.class,true,Window.class,boolean.class);
        WindowInsetsControllerCompat.class.getConstructor(Window.class,View.class);
        require(WindowInsetsCompat.Type.class,"systemBars",int.class,true);
        require(WindowInsetsControllerCompat.class,"hide",void.class,false,int.class);
        require(WindowInsetsControllerCompat.class,"setSystemBarsBehavior",void.class,false,int.class);
        require(CustomTabsClient.class,"getPackageName",String.class,true,Context.class,List.class);
        Class<?> builder=CustomTabsIntent.Builder.class;
        builder.getConstructor();
        for(String method:new String[]{"setBookmarksButtonEnabled","setDownloadButtonEnabled","setSendToExternalDefaultHandlerEnabled","setShowTitle"})
            require(builder,method,builder,false,boolean.class);
        require(builder,"setShareState",builder,false,int.class);
        require(builder,"setInitialActivityHeightPx",builder,false,int.class,int.class);
        require(builder,"build",CustomTabsIntent.class,false);
        DiagnosticLog.note("OAuth AndroidX API preflight passed");
    }
    private static void require(Class<?> owner,String method,Class<?> result,boolean isStatic,Class<?>... args) throws ReflectiveOperationException {
        var actual=owner.getMethod(method,args);
        if(actual.getReturnType()!=result || Modifier.isStatic(actual.getModifiers())!=isStatic)
            throw new NoSuchMethodException(owner.getName()+"."+method);
    }
}
