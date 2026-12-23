"""Usage: python check_sdk_symbols.py <CarStream-2.0.5-inner.apk>  (needs: pip install androguard loguru)
Verify every SDK member used by OwO CarTube exists in the real dex of CarStream 2.0.5, incl. inherited ones."""
import sys
from loguru import logger; logger.remove()
from androguard.misc import AnalyzeAPK
a,d,dx=AnalyzeAPK(sys.argv[1])
C={c.name:c.get_vm_class() for c in dx.get_classes() if not c.is_external()}
def chain(n):
    while n in C:
        yield n; n=C[n].get_superclassname()
def has_method(cls,name,desc):
    for n in chain(cls):
        for m in C[n].get_methods():
            fl=m.get_access_flags_string()
            if m.get_name()==name and m.get_descriptor().replace(" ","")==desc and ("public" in fl or "protected" in fl): return n
    return None
def has_field(cls,name,desc,static=None):
    for f in C[cls].get_fields():
        if f.get_name()==name and f.get_descriptor()==desc and "public" in f.get_access_flags_string(): return True
    return False
A="Lcom/google/android/apps/auto/sdk/"; S="Landroid/support/car/"; H=S+"hardware/"
checks=[
 ("M",S+"Car;","createCar","(Landroid/content/Context;"+S+"CarConnectionCallback;)"+S+"Car;"),
 ("M",S+"Car;","connect","()V"),("M",S+"Car;","disconnect","()V"),("M",S+"Car;","isConnected","()Z"),("M",S+"Car;","isConnecting","()Z"),
 ("M",S+"Car;","getCarManager","(Ljava/lang/String;)Ljava/lang/Object;"),("F",S+"Car;","SENSOR_SERVICE","Ljava/lang/String;"),
 ("M",S+"CarConnectionCallback;","onConnected","("+S+"Car;)V"),("M",S+"CarConnectionCallback;","onDisconnected","("+S+"Car;)V"),("M",S+"CarConnectionCallback;","<init>","()V"),
 ("F",H+"CarSensorManager;","SENSOR_RATE_NORMAL","I"),("F",H+"CarSensorManager;","SENSOR_TYPE_DRIVING_STATUS","I"),("F",H+"CarSensorManager;","SENSOR_TYPE_PARKING_BRAKE","I"),
 ("M",H+"CarSensorManager;","addListener","("+H+"CarSensorManager$OnSensorChangedListener;II)Z"),
 ("M",H+"CarSensorManager;","getLatestSensorEvent","(I)"+H+"CarSensorEvent;"),("M",H+"CarSensorManager;","isSensorSupported","(I)Z"),
 ("M",H+"CarSensorManager;","removeListener","("+H+"CarSensorManager$OnSensorChangedListener;)V"),
 ("M",H+"CarSensorManager$OnSensorChangedListener;","onSensorChanged","("+H+"CarSensorManager;"+H+"CarSensorEvent;)V"),
 ("F",H+"CarSensorEvent;","sensorType","I"),
 ("M",H+"CarSensorEvent;","getDrivingStatusData","()"+H+"CarSensorEvent$DrivingStatusData;"),
 ("M",H+"CarSensorEvent;","getParkingBrakeData","()"+H+"CarSensorEvent$ParkingBrakeData;"),
 ("M",H+"CarSensorEvent$DrivingStatusData;","isVideoRestricted","()Z"),("F",H+"CarSensorEvent$ParkingBrakeData;","isEngaged","Z"),
 ("M",A+"CarActivity;","getCarUiController","()"+A+"CarUiController;"),
 ("M",A+"CarActivity;","onCreate","(Landroid/os/Bundle;)V"),("M",A+"CarActivity;","onStart","()V"),("M",A+"CarActivity;","onStop","()V"),
 ("M",A+"CarActivity;","onDestroy","()V"),("M",A+"CarActivity;","onBackPressed","()V"),
 ("M",A+"CarActivity;","onKeyDown","(ILandroid/view/KeyEvent;)Z"),("M",A+"CarActivity;","onKeyUp","(ILandroid/view/KeyEvent;)Z"),
 ("M",A+"CarActivity;","setContentView","(Landroid/view/View;)V"),("M",A+"CarActivity;","setIgnoreConfigChanges","(I)V"),
 ("M",A+"CarActivityService;","getCarActivity","()Ljava/lang/Class;"),
 ("M",A+"CarUiController;","getStatusBarController","()"+A+"StatusBarController;"),
 ("M",A+"StatusBarController;","hideAppHeader","()V"),("M",A+"StatusBarController;","hideConnectivityLevel","()V"),
 ("M",A+"CarToast;","makeText","(Landroid/content/Context;Ljava/lang/CharSequence;I)Landroid/widget/Toast;"),
]
bad=0
for kind,cls,name,desc in checks:
    if cls not in C: print("MISSING CLASS",cls); bad+=1; continue
    if kind=="M":
        where=has_method(cls,name,desc); ok=where is not None
        print(("OK  " if ok else "FAIL"),"method",cls.split('/')[-1],name,desc, ("(declared in "+where.split('/')[-1]+")" if ok and where!=cls else ""))
    else:
        ok=has_field(cls,name,desc); print(("OK  " if ok else "FAIL"),"field ",cls.split('/')[-1],name,desc)
    bad+= (not ok)
# abstractness / supertypes my code relies on
print("\nCarActivityService.getCarActivity abstract:", any(m.get_name()=="getCarActivity" and "abstract" in m.get_access_flags_string() for m in C[A+"CarActivityService;"].get_methods()))
print("CarActivity is ContextWrapper (so 'this' is a Context):", "Landroid/content/ContextWrapper;" in list(chain(A+"CarActivity;"))+[C[n].get_superclassname() for n in chain(A+"CarActivity;")])
print("CarConnectionCallback abstract class:", "abstract" in C[S+"CarConnectionCallback;"].get_access_flags_string(), "| OnSensorChangedListener interface:", "interface" in C[H+"CarSensorManager$OnSensorChangedListener;"].get_access_flags_string())
print("\nRESULT:", "ALL SDK SYMBOLS PRESENT" if not bad else f"{bad} PROBLEM(S)")
sys.exit(1 if bad else 0)
