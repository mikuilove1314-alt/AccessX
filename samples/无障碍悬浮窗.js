/* 无障碍悬浮窗 · 单 JS 模块
 * 依赖 App v5.9+ 的 JSBridge：floatOpen / floatClose / floatEval / floatShown / stopSelf
 * 窗口里的「关闭」会同时结束本模块，列表开关自动弹回
 * 悬浮窗内的网页通过 window.AX 调回原生：back / click / swipe / exec / close / resize / move / toast
 */
(function () {
  if (typeof JSBridge === 'undefined' || typeof JSBridge.floatOpen !== 'function') {
    try { JSBridge.log('需要 AccessX v5.8+ 才支持自定义悬浮窗'); } catch (e) {}
    return;
  }
  if (JSBridge.floatShown && JSBridge.floatShown()) JSBridge.floatClose();

  var W = 250;
  var H = 168;
  var X = 20;
  var Y = 220;

  var css = ''
    + '*{box-sizing:border-box;-webkit-tap-highlight-color:transparent;}'
    + 'html,body{margin:0;height:100%;background:transparent;'
    + 'font-family:-apple-system,"PingFang SC","Noto Sans CJK SC",sans-serif;}'
    + '#card{height:100%;border-radius:18px;background:#FFFFFF;'
    + 'box-shadow:0 6px 22px rgba(17,17,20,.22);padding:12px 12px 10px;display:flex;'
    + 'flex-direction:column;}'
    + '#top{display:flex;align-items:center;gap:6px;}'
    + '#dot{width:8px;height:8px;border-radius:4px;background:#22C55E;flex:none;}'
    + '#ttl{font-size:12.5px;font-weight:700;color:#111114;letter-spacing:.2px;}'
    + '#sub{margin-top:3px;font-size:10.5px;color:#8A8A8E;}'
    + '#grid{margin-top:10px;flex:1;display:grid;grid-template-columns:1fr 1fr;gap:8px;}'
    + '.b{border:none;border-radius:12px;background:#F3F3F6;color:#111114;font-size:12px;'
    + 'font-weight:600;display:flex;align-items:center;justify-content:center;gap:5px;}'
    + '.b:active{background:#E7E7EC;}'
    + '#close{background:#FDECEC;color:#E5484D;font-weight:700;}'
    + '.i{font-size:13px;line-height:1;}';

  var html = ''
    + '<!DOCTYPE html><html><head><meta charset="utf-8">'
    + '<meta name="viewport" content="width=device-width,initial-scale=1,user-scalable=no">'
    + '<style>' + css + '</style></head><body>'
    + '<div id="card">'
    + '  <div id="top"><div id="dot"></div><div id="ttl">AccessX 悬浮窗</div></div>'
    + '  <div id="sub">拖动上方细条可移动 · 无障碍直连</div>'
    + '  <div id="grid">'
    + '    <button class="b" id="back"><span class="i">◀</span>返回</button>'
    + '    <button class="b" id="home"><span class="i">⌂</span>桌面</button>'
    + '    <button class="b" id="rec"><span class="i">▤</span>最近任务</button>'
    + '    <button class="b" id="close">关闭</button>'
    + '  </div>'
    + '</div>'
    + '<script>'
    + 'function put(s){try{AX.log(String(s));}catch(e){}}'
    + 'function shot(v){if(!v){try{AX.toast("执行失败，检查 Shizuku");}catch(e){}}}'
    + 'var el;'
    + 'el=document.getElementById("back");'
    + 'el.onclick=function(){put("back="+AX.back());};'
    + 'el=document.getElementById("home");'
    + 'el.onclick=function(){put("home: "+AX.exec("input keyevent 3"));};'
    + 'el=document.getElementById("rec");'
    + 'el.onclick=function(){put("recents: "+AX.exec("input keyevent 187"));};'
    + 'el=document.getElementById("close");'
    + 'el.onclick=function(){AX.close();};'
    + 'document.addEventListener("contextmenu",function(e){e.preventDefault();});'
    + '<\/script></body></html>';

  var ok = JSBridge.floatOpen(html, W, H, X, Y);
  JSBridge.log('无障碍悬浮窗 => ' + (ok ? '已打开，点窗口里的按钮试试' : '打开失败：确认无障碍服务已开启'));
  if (!ok && typeof JSBridge.stopSelf === 'function') JSBridge.stopSelf();
})();
