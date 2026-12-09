/**
 * PPT 单文件 HTML 生成器（纯函数，无 DOM 依赖）。
 * 输入结构化 slides JSON，输出 1280×720 的可直接演示 HTML。
 */

export const PPT_STYLE_LIST = [
  { id: 'business', name: '商务简约', color: '#4D6BFE' },
  { id: 'tech', name: '科技未来', color: '#00B4D8' },
  { id: 'academic', name: '学术严谨', color: '#8B5E3C' },
  { id: 'creative', name: '创意活力', color: '#F56565' },
  { id: 'minimal', name: '极简白', color: '#718096' }
]

const STYLES = {
  business: {
    bg: '#ffffff',
    bodyBg: '#e8ecf5',
    ink: '#16213e',
    sub: '#5b6b8c',
    accent: '#4D6BFE',
    soft: '#eef2ff',
    line: '#e3e8f5',
    font: "'PingFang SC','Microsoft YaHei','Noto Sans SC',sans-serif",
    mono: "'JetBrains Mono','SF Mono',Consolas,monospace"
  },
  tech: {
    bg: '#0b1220',
    bodyBg: '#05080f',
    ink: '#e6f7ff',
    sub: '#8fb3c9',
    accent: '#00B4D8',
    soft: '#102437',
    line: '#1b3a52',
    font: "'PingFang SC','Microsoft YaHei','Noto Sans SC',sans-serif",
    mono: "'JetBrains Mono','SF Mono',Consolas,monospace"
  },
  academic: {
    bg: '#f7f4ee',
    bodyBg: '#e9e4d8',
    ink: '#2D3748',
    sub: '#6b7280',
    accent: '#8B5E3C',
    soft: '#efe7d8',
    line: '#ddd5c5',
    font: "'Songti SC','SimSun','Noto Serif SC',serif",
    mono: "'JetBrains Mono','SF Mono',Consolas,monospace"
  },
  creative: {
    bg: '#fff7f2',
    bodyBg: '#f3e4da',
    ink: '#2b1f1a',
    sub: '#7a5c4d',
    accent: '#F56565',
    soft: '#ffe4de',
    line: '#f2d6ca',
    font: "'PingFang SC','Microsoft YaHei','Noto Sans SC',sans-serif",
    mono: "'JetBrains Mono','SF Mono',Consolas,monospace"
  },
  minimal: {
    bg: '#ffffff',
    bodyBg: '#ececec',
    ink: '#111111',
    sub: '#6b7280',
    accent: '#718096',
    soft: '#f3f4f6',
    line: '#e5e7eb',
    font: "'Helvetica Neue','PingFang SC','Microsoft YaHei',sans-serif",
    mono: "'JetBrains Mono','SF Mono',Consolas,monospace"
  }
}

function esc(value) {
  return String(value == null ? '' : value)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;')
}

function bulletText(item) {
  if (item == null) return ''
  if (typeof item === 'string') return item
  if (typeof item === 'object') return item.text || item.title || item.content || ''
  return String(item)
}

function normalizeSlides(title, slides) {
  const list = (Array.isArray(slides) ? slides : [])
    .filter(Boolean)
    .map((slide) => {
      const type = slide.type === 'title' || slide.type === 'section' || slide.type === 'closing'
        ? slide.type
        : 'content'
      return {
        type,
        title: slide.title || '',
        subtitle: slide.subtitle || '',
        bullets: (slide.bullets || []).map(bulletText).filter(Boolean),
        // 图示以 Mermaid 源文本形式随页展示，便于演示时对照或后续人工绘制
        diagram: typeof slide.diagram === 'string' ? slide.diagram : ''
      }
    })

  if (!list.length || list[0].type !== 'title') {
    list.unshift({ type: 'title', title: title || '演示文稿', subtitle: '', bullets: [] })
  }
  if (list[0] && !list[0].subtitle) {
    list[0].subtitle = '由 AI 生成的结构化演示文稿'
  }
  if (list[list.length - 1].type !== 'closing') {
    list.push({ type: 'closing', title: '谢谢观看', subtitle: '期待与你交流', bullets: [] })
  }
  return list
}

function chrome(deckTitle, index, total) {
  const year = new Date().getFullYear()
  return `<div class="chrome-top"><span>${esc(deckTitle)}</span><span>${year}</span></div>
<div class="chrome-bottom"><span>AI PRESENTATION</span><span>${index + 1} / ${total}</span></div>`
}

function renderSlide(slide, index, total, deckTitle) {
  const active = index === 0 ? ' active' : ''
  const pad = String(index + 1).padStart(2, '0')
  const head = chrome(deckTitle, index, total)
  const diagram = slide.diagram
    ? `<div class="diagram-block stagger"><span class="diagram-label">图示（Mermaid 源）</span><pre class="diagram-code">${esc(slide.diagram)}</pre></div>`
    : ''

  if (slide.type === 'title') {
    return `<section class="slide s-cover${active}">
${head}
<div class="cover-main">
  <span class="kicker stagger">PRESENTATION</span>
  <h1 class="h-display stagger">${esc(slide.title)}</h1>
  <p class="lead stagger">${esc(slide.subtitle)}</p>
</div>
<div class="meta-grid">
  <div class="meta-item stagger"><span class="meta-label">主题</span><span class="meta-value">${esc(slide.title)}</span></div>
  <div class="meta-item stagger"><span class="meta-label">页数</span><span class="meta-value">${total} PAGES</span></div>
  <div class="meta-item stagger"><span class="meta-label">年份</span><span class="meta-value">${new Date().getFullYear()}</span></div>
</div>
${diagram}
</section>`
  }

  if (slide.type === 'section') {
    return `<section class="slide s-section${active}">
${head}
<div class="section-index stagger">${pad}</div>
<h2 class="h-1 stagger">${esc(slide.title)}</h2>
<div class="rule stagger"></div>
${diagram}
</section>`
  }

  if (slide.type === 'closing') {
    return `<section class="slide s-closing${active}">
${head}
<div class="closing-main">
  <span class="kicker stagger">THANK YOU</span>
  <h1 class="h-1 stagger">${esc(slide.title || '谢谢观看')}</h1>
  <p class="lead stagger">${esc(slide.subtitle || '期待与你交流')}</p>
</div>
${diagram}
</section>`
  }

  const dense = slide.bullets.length > 6 ? ' dense' : ''
  const bullets = slide.bullets.length
    ? slide.bullets
        .map(
          (text, i) =>
            `<div class="bullet-card stagger"><span class="bullet-num">${String(i + 1).padStart(2, '0')}</span><span>${esc(text)}</span></div>`
        )
        .join('\n')
    : '<div class="bullet-card stagger"><span class="bullet-num">01</span><span>暂无要点</span></div>'

  return `<section class="slide s-content${active}">
${head}
<div class="content-head">
  <span class="kicker stagger">SECTION ${pad}</span>
  <h2 class="h-1 stagger">${esc(slide.title || '内容页')}</h2>
</div>
<div class="bullet-grid${dense}">
${bullets}
</div>
${diagram}
</section>`
}

function styleCss(s) {
  return `*{box-sizing:border-box;margin:0;padding:0}
html,body{height:100%;background:${s.bodyBg};color:${s.ink};font-family:${s.font};-webkit-font-smoothing:antialiased}
body{overflow:hidden}
#deck{position:fixed;width:1280px;height:720px;top:50%;left:50%;transform:translate(-50%,-50%) scale(1);background:${s.bg};box-shadow:0 10px 60px rgba(0,0,0,.18),0 2px 8px rgba(0,0,0,.08);overflow:hidden;color:${s.ink}}
.slide{position:absolute;inset:0;padding:56px 72px;display:grid;align-content:center;opacity:0;visibility:hidden;transition:opacity .5s cubic-bezier(.2,.7,.2,1),visibility .5s}
.slide.active{opacity:1;visibility:visible}
.chrome-top,.chrome-bottom{position:absolute;left:72px;right:72px;display:flex;justify-content:space-between;align-items:center;font-family:${s.mono};font-size:11px;letter-spacing:.14em;color:${s.sub};text-transform:uppercase}
.chrome-top{top:26px}
.chrome-bottom{bottom:26px}
.kicker{display:inline-block;font-family:${s.mono};font-size:11px;letter-spacing:.2em;text-transform:uppercase;color:${s.accent};margin-bottom:18px}
.h-display{font-size:86px;line-height:1.04;font-weight:200;letter-spacing:-.02em;color:${s.ink}}
.h-1{font-size:52px;line-height:1.1;font-weight:300;letter-spacing:-.01em;color:${s.ink}}
.lead{font-size:18px;line-height:1.7;color:${s.sub};max-width:64ch}
.s-cover{grid-template-rows:1fr auto;align-content:stretch}
.cover-main{align-self:center;max-width:1000px}
.meta-grid{display:grid;grid-template-columns:repeat(3,1fr);gap:28px;border-top:1px solid ${s.line};padding-top:22px}
.meta-item{display:flex;flex-direction:column;gap:6px}
.meta-label{font-family:${s.mono};font-size:10px;letter-spacing:.16em;color:${s.sub};text-transform:uppercase}
.meta-value{font-size:14px;color:${s.ink};overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.s-section{grid-template-rows:auto auto auto;align-content:center;gap:8px}
.section-index{font-family:${s.mono};font-size:132px;line-height:1;font-weight:200;color:${s.soft};letter-spacing:-.04em}
.rule{width:96px;height:4px;background:${s.accent};border-radius:999px;margin-top:18px}
.content-head{max-width:1000px}
.bullet-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:16px;margin-top:34px;max-height:430px;overflow:hidden}
.bullet-grid.dense{grid-template-columns:repeat(2,minmax(0,1fr));gap:12px}
.bullet-card{display:flex;gap:14px;align-items:flex-start;background:${s.soft};border:1px solid ${s.line};border-radius:14px;padding:18px 20px;font-size:16px;line-height:1.62;color:${s.ink};min-height:72px}
.bullet-grid.dense .bullet-card{font-size:14px;padding:14px 16px;min-height:60px}
.bullet-num{font-family:${s.mono};font-size:11px;color:${s.accent};padding-top:3px;flex-shrink:0}
.diagram-block{margin-top:24px;max-height:220px;overflow:hidden}
.diagram-label{font-family:${s.mono};font-size:10px;letter-spacing:.16em;text-transform:uppercase;color:${s.sub};display:block;margin-bottom:6px}
.diagram-code{margin:0;padding:12px 14px;background:${s.soft};border:1px solid ${s.line};border-radius:10px;font-family:${s.mono};font-size:11px;line-height:1.5;color:${s.ink};white-space:pre-wrap;word-break:break-word;max-height:190px;overflow:auto}
.s-closing{align-content:center}
.closing-main{max-width:900px}
.dots{position:absolute;bottom:18px;left:50%;transform:translateX(-50%);display:flex;gap:8px;z-index:20}
.dot{width:8px;height:8px;border-radius:999px;background:${s.line};cursor:pointer;transition:width .25s,background .25s}
.dot.active{width:26px;background:${s.accent}}
.stagger{opacity:0;transform:translateY(16px)}
.slide.active .stagger{animation:rise .6s cubic-bezier(.2,.7,.2,1) forwards}
.slide.active .stagger:nth-child(2){animation-delay:.08s}
.slide.active .stagger:nth-child(3){animation-delay:.16s}
.slide.active .stagger:nth-child(4){animation-delay:.24s}
.slide.active .stagger:nth-child(5){animation-delay:.32s}
@keyframes rise{to{opacity:1;transform:none}}
@media print{html,body{background:${s.bg}}#deck{position:static;transform:none;box-shadow:none}.slide{position:relative;opacity:1;visibility:visible;page-break-after:always}.dots{display:none}.stagger{opacity:1;transform:none}}`
}

/**
 * 生成可直接打开演示的单文件 HTML。
 * @param {{title?: string, slides?: Array, styleId?: string, brand?: string}} options
 * @returns {string}
 */
export function buildPptHtml(options = {}) {
  const title = options.title || '演示文稿'
  const style = STYLES[options.styleId] || STYLES.business
  const slides = normalizeSlides(title, options.slides)
  const total = slides.length
  const brand = options.brand || title
  const sections = slides.map((slide, i) => renderSlide(slide, i, total, brand)).join('\n')
  const dots = slides.map((_, i) => `<span class="dot${i === 0 ? ' active' : ''}" data-i="${i}"></span>`).join('')

  return `<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>${esc(title)}</title>
<style>${styleCss(style)}</style>
</head>
<body>
<div id="deck">
${sections}
<div class="dots">${dots}</div>
</div>
<script>
(function(){
  var deck = document.getElementById('deck');
  var slides = Array.prototype.slice.call(document.querySelectorAll('.slide'));
  var dots = Array.prototype.slice.call(document.querySelectorAll('.dot'));
  var index = 0;
  function render(){
    slides.forEach(function(s, i){ s.classList.toggle('active', i === index); });
    dots.forEach(function(d, i){ d.classList.toggle('active', i === index); });
  }
  function go(next){
    index = (next + slides.length) % slides.length;
    render();
  }
  function fit(){
    var scale = Math.min((window.innerWidth - 48) / 1280, (window.innerHeight - 48) / 720);
    deck.style.transform = 'translate(-50%,-50%) scale(' + scale + ')';
  }
  window.addEventListener('resize', fit);
  fit();
  render();
  document.addEventListener('keydown', function(e){
    if (e.key === 'ArrowRight' || e.key === 'ArrowDown' || e.key === ' ') { e.preventDefault(); go(index + 1); }
    if (e.key === 'ArrowLeft' || e.key === 'ArrowUp') { e.preventDefault(); go(index - 1); }
    if (e.key === 'Home') { e.preventDefault(); go(0); }
    if (e.key === 'End') { e.preventDefault(); go(slides.length - 1); }
  });
  dots.forEach(function(d){
    d.addEventListener('click', function(e){ e.stopPropagation(); go(Number(d.getAttribute('data-i'))); });
  });
  deck.addEventListener('click', function(e){
    var rect = deck.getBoundingClientRect();
    var x = (e.clientX - rect.left) / rect.width;
    if (x > 0.55) { go(index + 1); } else if (x < 0.45) { go(index - 1); }
  });
  var wheelLock = 0;
  deck.addEventListener('wheel', function(e){
    var now = Date.now();
    if (now - wheelLock < 520) { return; }
    wheelLock = now;
    if (e.deltaY > 0 || e.deltaX > 0) { go(index + 1); } else { go(index - 1); }
  }, { passive: true });
})();
</script>
</body>
</html>`
}
