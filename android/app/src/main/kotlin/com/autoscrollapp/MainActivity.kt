package com.autoscrollapp

import com.autoscrollapp.modules.AutoScrollPlugin
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine

class MainActivity : FlutterActivity() {

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        // Manually register the AutoScroll bridge plugin.
        flutterEngine.plugins.add(AutoScrollPlugin())
    }
}
