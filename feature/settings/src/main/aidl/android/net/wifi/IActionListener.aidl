// Same as the platform's hidden interface; the Wi-Fi service calls it back when an action finishes.
package android.net.wifi;

oneway interface IActionListener {
    void onSuccess();
    void onFailure(int reason);
}
