import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
const read=p=>readFileSync(new URL('../'+p,import.meta.url),'utf8');
const manifest=JSON.parse(read('app/src/main/assets/extensions/youtube/manifest.json'));
assert.deepEqual(manifest.content_scripts[0].matches,['https://m.youtube.com/*','https://www.youtube.com/*']);
assert.equal(manifest.content_scripts[0].all_frames,false);
assert.deepEqual(manifest.content_scripts[0].css,['fullscreen-video.css','browser-video-presentation.css','bottom-navigation.css','you-account-hide.css','content-filters.css','watch-landscape.css']);
assert.ok(read('app/src/main/assets/extensions/youtube/fullscreen-video.css').includes('object-fit: contain'));
assert.deepEqual(manifest.permissions,['geckoViewAddons','nativeMessaging','nativeMessagingFromContent']);
assert.ok(!manifest.permissions.includes('cookies'));
assert.deepEqual(manifest.content_scripts[0].js,['content-filters.js','browser-codec.js','anti-translate.js','browser-background.js','site-ui.js','browser-video-presentation.js','legacy/miniplayer-navigation.js','watch-poster.js','feed-navigation.js','channel-navigation.js','website-home.js','home-settings.js','menu-settings.js','you-account-hide.js','website-back.js','feed-start.js','browser-browse-pip.js','native-inline.js','native-extras.js','fullscreen-state.js','hdr-bridge.js','watch-landscape.js','watch-comments.js','watch-recommendations.js','page-read-ahead.js','bottom-navigation.js']);
assert.equal(read('app/src/main/assets/extensions/youtube/site-ui.js'),read('app/src/main/assets/site-ui.js'),'Packaged customization must match the tested suppressor');
const gradle=read('app/build.gradle.kts');
assert.match(gradle,/applicationId = "app.geckotube.android"/,'Keep side-by-side identity');
assert.match(gradle,/ENABLE_NATIVE_PLAYBACK", "true"/);
assert.doesNotMatch(gradle,/implementation\("androidx\.webkit:/);
console.log('Gecko packaging boundaries passed: isolated app, scoped UI extension, no WebView dependency');

const mainActivity=read('app/src/main/AndroidManifest.xml').match(/<activity android:name="\.MainActivity"[^>]+/)[0];
assert.match(mainActivity,/supportsPictureInPicture="true"/);
for(const change of ['screenLayout','screenSize','smallestScreenSize','orientation'])assert.ok(mainActivity.includes(change),'Browser PiP must handle '+change+' and restore layout after recreation');

assert.deepEqual(manifest.web_accessible_resources,['anti-translate/*.js']);
assert.ok(!manifest.permissions.includes('storage'));

assert.match(gradle,/geckoview-nightly-omni:160\.0\.20261022084508/,'Prototype uses a pinned clone-capable Gecko runtime');
assert.match(gradle,/exclude\(group="org\.mozilla\.geckoview",module="geckoview-omni"\)/,'Do not package two Gecko runtimes');

const browseActivity=read('app/src/main/AndroidManifest.xml').match(/<activity android:name="\.BrowserPipActivity"[^>]+/)[0];
assert.match(browseActivity,/exported="false"/);assert.match(browseActivity,/supportsPictureInPicture="true"/);assert.match(browseActivity,/taskAffinity="\$\{applicationId\}\.browserpip"/);

const mainSource=read('app/src/main/java/com/harmotube/android/MainActivity.kt');
const back=mainSource.slice(mainSource.indexOf('private fun back()'),mainSource.indexOf('override fun onStart()'));
assert.ok(back.indexOf('settingsPane!=null')<back.indexOf('backAction('),'settings close first');
assert.ok(back.indexOf('fullscreen.onBackPressed()')<back.indexOf('backAction('),'fullscreen exits before feed policy');
const settingsBack=back.match(/if\(tab!=null && \(BrowserUiPolicy\.websiteHistory\(tab\.content\.url, [^\n]+\) \|\| tab\.content\.url=="about:license"\)\)\{[\s\S]*?\n        \}/)?.[0];
assert.ok(settingsBack,'auxiliary pages/licenses use ordinary history');
assert.match(settingsBack,/canGoBack.*sessions\.goBack/);assert.match(settingsBack,/youNavigation\.origin\(tab\.id\)/,'new-window fallback retains its You source');assert.match(settingsBack,/tabs\.any \{it\.id==source\}\)app\.store\.dispatch\(TabListAction\.SelectTabAction\(source\)\)/,'fallback selects the live source session only when it still exists');
assert.doesNotMatch(back.replace(settingsBack,''),/session\.onBackPressed|sessions\.goBack|sessions\.loadUrl|returnToFeed/,'all player/feed Back paths match baseline');
assert.match(back,/SCROLL_TOP -> scrollFeedToTop\(\)/,'scroll existing Gecko page to top');
assert.match(back,/Intent\(Intent\.ACTION_MAIN\)\.addCategory\(Intent\.CATEGORY_HOME\)/,'exit means show the phone launcher');
assert.match(back,/pip \|\| mini\.source!=null/,'PiP existence, not playing state, selects top/Home behavior');
assert.doesNotMatch(back,/clonePip\.close|finish\(|controller\?\.pause/,'Back preserves paused or playing separate PiP');

assert.match(back,/!app\.retainedHome\.backToHome\(\)/,'watch/channel/feed-top Back returns to YouTube Home before launcher');
const home=mainSource.slice(mainSource.indexOf('private fun home()'),mainSource.indexOf('private fun scrollFeedToTop()'));
assert.ok(home.indexOf('retainedHome.showHome()')<home.indexOf('clonePip.close(false)'),'retained Home preserves existing PiP rather than closing it');
assert.match(home,/deferHomeForPip\(\)/,'playing Home waits for the existing PiP entry before selecting feed');
const coordinator=read('app/src/main/java/com/harmotube/android/RetainedHome.kt');
assert.doesNotMatch(coordinator,/browser_miniplayer/,'retention belongs to Gecko video-only PiP setting');
assert.match(coordinator,/getBoolean\("gecko_clone_pip",true\)/);
const open=coordinator.slice(coordinator.indexOf('fun openFromHome('),coordinator.indexOf('fun showHome('));
assert.ok(open.indexOf('clonePip.close(false)')<open.indexOf('val watch=createTab'),'new feed video closes PiP before opening replacement');
assert.doesNotMatch(open,/sessions\.loadUrl/,'opening watch must not navigate the retained homepage');
const bridge=read('app/src/main/java/com/harmotube/android/HdrBridge.kt');
assert.match(bridge,/put\("retainMobileFeed",app\.retainedHome\.enabled\)/);
assert.match(bridge,/inAppMiniEnabled \|\| app\.retainedHome\.enabled/,'new watch autoplay is independent of legacy setting');
const pipActivity=read('app/src/main/java/com/harmotube/android/BrowserPipActivity.kt');
assert.ok(pipActivity.indexOf('focusPipSource()')<pipActivity.indexOf('app.clonePip.close(false,restoringSource=restoring)',pipActivity.indexOf('private fun returnToBrowser()')),'expanding PiP selects original watch session');

assert.ok(home.indexOf('retainedHome.transitioning')<home.indexOf('retainedHome.homeSelected'),'Home during creation queues feed return instead of racing source navigation');
assert.match(open,/homeAfterPip=null;returnAfterOpen=false/,'new video cannot inherit a deferred Home action from an old transaction');

const dragSource=read('app/src/main/java/com/harmotube/android/MainActivity.kt');
const dispatch=dragSource.slice(dragSource.indexOf('override fun dispatchTouchEvent'),dragSource.indexOf('private fun launchSeparateNative()'));
assert.doesNotMatch(dispatch,/requestBrowsePip\(/,'MOVE cannot launch a Gecko PiP request directly');
assert.match(dispatch,/if\(commit\)finishPipDrag\(source\)/,'only valid release commits a handoff');
const finish=dragSource.slice(dragSource.indexOf('private fun finishPipDrag'),dragSource.indexOf('override fun dispatchTouchEvent'));
assert.ok(finish.indexOf('finishBrowseDrag(')<finish.indexOf('requestBrowsePip('),'browser cancellation acknowledgement precedes clone request');
const diag=read('app/src/main/java/com/harmotube/android/PipDiagnostics.kt');
assert.doesNotMatch(diag,/videoId|title|url|Throwable|Exception|cookie|token/i,'diagnostic schema cannot accept browsing identifiers or exception messages');
const clone=read('app/src/main/java/com/harmotube/android/GeckoClonePip.kt');
assert.match(clone,/val ready get\(\)=gate.ready/,'keep engine readiness, never restore rejected draw-admission gate');
assert.match(clone,/session.loadUri\("about:blank"\)/,'keep initial clone presentation document');

const displayWatch=read('app/src/main/java/com/harmotube/android/CloneDisplayWatch.kt');
assert.match(mainSource,/cloneDisplayWatch=app\.clonePip\.watchDisplay/,'automatic Home PiP uses the same retry binding');
assert.match(pipActivity,/displayWatch=app\.clonePip\.watchDisplay/,'separate browsing PiP uses attachment/layout retries');
assert.doesNotMatch(mainSource+pipActivity,/doOnLayout/,'no one-shot initialization remains in either host');
for(const listener of ['addOnAttachStateChangeListener','addOnLayoutChangeListener','addOnPreDrawListener','removeOnAttachStateChangeListener','removeOnLayoutChangeListener','removeOnPreDrawListener'])assert.ok(displayWatch.includes(listener),'register/remove '+listener);
assert.match(displayWatch,/handler\.removeCallbacks\(check\)/,'close removes posted checks');
assert.match(displayWatch,/reported\.add\(stage\)/,'repeated zero-size layouts do not spam logs');
assert.ok(pipActivity.indexOf('displayWatch?.close()',pipActivity.indexOf('override fun cloneClosed'))<pipActivity.indexOf('view?.releaseSession()',pipActivity.indexOf('override fun cloneClosed')),'detach observer before releasing view/session');
assert.match(clone,/val request=requestId;val attempt=trace/,'layout callbacks retain original request diagnostics rather than label a newer request');

assert.match(mainSource,/setOnChildScrollUpCallback[^\n]*!pullRefreshAllowed\(\)/,'video-page refresh is blocked before gesture admission');
assert.match(mainSource,/setOnRefreshListener[^\n]*if\(pullRefreshAllowed\(\)\)refresh.onRefresh\(\)/,'queued refresh cannot reload after navigation into watch');
assert.doesNotMatch(mainSource,/swipe\.isEnabled=!/,'gesture/settings/fullscreen cleanup never blindly enables refresh');
assert.match(mainSource,/renderTabs\(\);updatePullRefresh\(\);updateBrowserPip\(\)/,'route changes update refresh admission');

assert.match(clone,/BrowserPipClosePolicy\.pause\(pause,app\.visibleTabs\(\)\.any/,'PiP cleanup checks source tab accessibility');
assert.match(clone,/if\(shouldPause && info!=null\)\{\s*app\.hdr\.cancelFeedStart\(info\.tabId\)\s*app\.store\.state\.tabs[^\n]+controller\?\.pause\(\)/,'hidden cleanup cancels one-shot startup and pauses original media');
assert.match(pipActivity,/val restoring=app\.retainedHome\.focusPipSource\(\)/,'only actual source restoration exempts hidden expansion from pause');

assert.doesNotMatch(mainSource,/tabStrip|New tab \(maximum|private fun closeTab|private fun menu\(|menuButton/,'tab bar retired without replacement navigation UI');
assert.match(mainSource,/heading\("About"\)/);assert.match(mainSource,/page\.action\("Licenses","Third-party software and acknowledgements"\)/);

assert.match(settingsBack,/clonePip\.active \|\| app\.browserPip!=null \|\| mini\.source!=null \|\| app\.retainedHome\.transitioning/,'active/pending PiP and retained transitions keep original app Back');
assert.ok(back.indexOf('inlineNative.active')<back.indexOf('websiteHistory('));assert.ok(back.indexOf('fullscreen.onBackPressed()')<back.indexOf('websiteHistory('));

assert.match(mainSource,/app\.youNavigation\.reconcile\(app\.store\.state\.tabs\.map/,'context survives via app-owned sessions');
assert.match(settingsBack,/app\.youNavigation\.fromYou\(tab\.id\)/,'only the selected session supplies You context');

const sameVideo=coordinator.slice(coordinator.indexOf('val pip=app.clonePip.state'),coordinator.indexOf('tabs.remember(id);busy=true'));
assert.match(sameVideo,/pip.videoId==HdrBridge.videoId\(url\)/);
assert.match(sameVideo,/focusPipSource\(\)/);
assert.match(sameVideo,/close\(false,restoringSource=true\)/);
assert.doesNotMatch(sameVideo,/discardBrowserTab|armFeedStart|controller.*pause|loadUrl/,'same-video feed expansion reuses playback');
const dismissSource=read('app/src/main/java/com/harmotube/android/GeckoClonePip.kt');
assert.match(dismissSource,/fun dismiss\(\)\{[\s\S]*?close\(true\)[\s\S]*?terminatePlaybackTab\(id\)/);
const terminate=coordinator.slice(coordinator.indexOf('fun terminatePlaybackTab('),coordinator.indexOf('fun deferHomeForPip('));
assert(terminate.indexOf('showHome(forceRoot=false)')<terminate.indexOf('discardBrowserTab(id)'),'restore browsing before removing selected source');
assert.match(terminate,/cancelFeedStart\(id\)/);
console.log('PiP session actions: same-video expansion bypasses replacement; explicit dismissal releases source after browsing restoration');
