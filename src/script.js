(function () {
  'use strict';

  var FALLBACK = {
    version: '1.0.0',
    apkUrl: 'https://github.com/owner/repo/releases/latest/download/face-alarm.apk',
    sha256: '',
    publishedAt: '',
    minSdk: 29,
    sizeBytes: 0
  };

  function formatSize(bytes) {
    if (!bytes || bytes <= 0) return null;
    return (bytes / (1024 * 1024)).toFixed(1) + ' MB';
  }

  function render(meta) {
    var versionText = '版本 ' + meta.version;
    var versionLine = document.getElementById('versionLine');
    var downloadVersion = document.getElementById('downloadVersion');
    var downloadLink = document.getElementById('downloadLink');
    var downloadMeta = document.getElementById('downloadMeta');
    var shaOutput = document.getElementById('shaOutput');
    var publishedAt = document.getElementById('publishedAt');

    if (versionLine) versionLine.textContent = versionText + ' · Android ' + (meta.minSdk || 29) + ' 及以上';
    if (downloadVersion) downloadVersion.textContent = versionText;
    if (downloadLink && meta.apkUrl) {
      downloadLink.href = meta.apkUrl;
      downloadLink.textContent = '下载 face-alarm.apk';
    }
    if (downloadMeta) {
      var size = formatSize(meta.sizeBytes);
      downloadMeta.textContent = 'Android ' + (meta.minSdk || 29) + ' 及以上' + (size ? ' · 约 ' + size : '');
    }
    if (shaOutput) {
      shaOutput.textContent = meta.sha256 ? meta.sha256 : '尚未发布构建，暂无校验值';
    }
    if (publishedAt && meta.publishedAt) {
      publishedAt.textContent = '发布时间：' + meta.publishedAt;
    }
  }

  function loadMeta() {
    if (typeof fetch !== 'function') {
      render(FALLBACK);
      return;
    }
    fetch('./latest.json', { cache: 'no-store' })
      .then(function (response) {
        if (!response.ok) throw new Error('latest.json unavailable');
        return response.json();
      })
      .then(function (meta) {
        render(Object.assign({}, FALLBACK, meta));
      })
      .catch(function () {
        render(FALLBACK);
      });
  }

  function wireCopyButton() {
    var button = document.getElementById('copySha');
    var output = document.getElementById('shaOutput');
    if (!button || !output) return;

    button.addEventListener('click', function () {
      var text = output.textContent.trim();
      if (!text || text.indexOf('尚未') === 0) return;
      var done = function () {
        var original = button.textContent;
        button.textContent = '已复制';
        window.setTimeout(function () { button.textContent = original; }, 1600);
      };
      if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(text).then(done, done);
      } else {
        var range = document.createRange();
        range.selectNodeContents(output);
        var selection = window.getSelection();
        selection.removeAllRanges();
        selection.addRange(range);
        done();
      }
    });
  }

  function wireMenu() {
    var toggle = document.getElementById('menuToggle');
    var nav = document.getElementById('siteNav');
    if (!toggle || !nav) return;

    toggle.addEventListener('click', function () {
      var open = nav.classList.toggle('is-open');
      toggle.setAttribute('aria-expanded', open ? 'true' : 'false');
    });

    nav.addEventListener('click', function (event) {
      if (event.target.tagName === 'A') {
        nav.classList.remove('is-open');
        toggle.setAttribute('aria-expanded', 'false');
      }
    });
  }

  loadMeta();
  wireCopyButton();
  wireMenu();
})();