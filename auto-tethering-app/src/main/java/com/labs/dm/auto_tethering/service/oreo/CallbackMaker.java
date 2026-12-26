package com.labs.dm.auto_tethering.service.oreo;

import android.content.Context;
import android.os.Build;

import androidx.annotation.RequiresApi;

import com.android.dx.Code;
import com.android.dx.DexMaker;
import com.android.dx.FieldId;
import com.android.dx.Local;
import com.android.dx.MethodId;
import com.android.dx.TypeId;
import com.labs.dm.auto_tethering.MyLog;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Modifier;

final class CallbackMaker {
    private static final String TAG = "CallbackMaker";
    private static Class<?> cachedCallbackClass;

    private Class<?> myTetheringCallbackClazz;

    @RequiresApi(api = Build.VERSION_CODES.LOLLIPOP)
    CallbackMaker(Context context, OnStartTetheringCallback callback) {
        if (cachedCallbackClass != null) {
            myTetheringCallbackClazz = cachedCallbackClass;
            return;
        }

        try {
            Class<?> callbackClass = Class.forName("android.net.ConnectivityManager$OnStartTetheringCallback");
            TypeId<?> systemCallbackTypeId = TypeId.get(callbackClass);

            DexMaker dexMaker = new DexMaker();
            TypeId<?> tetheringCallback = TypeId.get("LTetheringCallback;");
            dexMaker.declare(tetheringCallback, "TetheringCallback.generated", Modifier.PUBLIC, systemCallbackTypeId);

            TypeId<OnStartTetheringCallback> appCallbackTypeId = TypeId.get(OnStartTetheringCallback.class);
            FieldId<?, ?> myCallbackFieldId = tetheringCallback.getField(appCallbackTypeId, "callback");
            dexMaker.declare(myCallbackFieldId, Modifier.PRIVATE, null);

            generateConstructor(dexMaker, tetheringCallback, systemCallbackTypeId);

            File outputDir = context.getCodeCacheDir();
            ClassLoader loader = dexMaker.generateAndLoad(CallbackMaker.class.getClassLoader(), outputDir);
            myTetheringCallbackClazz = loader.loadClass("TetheringCallback");
            cachedCallbackClass = myTetheringCallbackClazz;
        } catch (ClassNotFoundException | IOException | RuntimeException e) {
            MyLog.e(TAG, e);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void generateConstructor(DexMaker dexMaker, TypeId declaringType, TypeId superType) {
        final MethodId superConstructor = superType.getConstructor();
        MethodId constructor = declaringType.getConstructor(TypeId.INT);
        Code constructorCode = dexMaker.declare(constructor, Modifier.PUBLIC);
        final Local thisRef = constructorCode.getThis(declaringType);
        constructorCode.invokeDirect(superConstructor, null, thisRef);
        constructorCode.returnVoid();
    }

    Class<?> getCallBackClass() {
        return myTetheringCallbackClazz;
    }
}
