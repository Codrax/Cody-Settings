// Same as the platform's hidden interface; the Wi-Fi service answers some queries through it.
package android.net.wifi;

oneway interface IBooleanListener {
    void onResult(boolean value);
}
