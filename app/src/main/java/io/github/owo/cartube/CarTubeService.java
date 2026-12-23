package io.github.owo.cartube;

import com.google.android.apps.auto.sdk.CarActivity;
import com.google.android.apps.auto.sdk.CarActivityService;

/**
 * Android Auto 投影入口。
 * 由 Android Auto（Google Play 服務的 car 元件）綁定，並建立 {@link CarTubeActivity}。
 */
public class CarTubeService extends CarActivityService {

    @Override
    public Class<? extends CarActivity> getCarActivity() {
        return CarTubeActivity.class;
    }
}
