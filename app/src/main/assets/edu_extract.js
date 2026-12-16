(function () {
  try {
    var collected = [];
    var visited = 0;

    // Some 教务 pages include legacy libraries that replace String.prototype.trim
    // with a whitespace stripper that also deletes internal newlines. Never call
    // .trim() on captured cell text; only strip the ends with a regex.
    function trimEnds(value) {
      return String(value || '').replace(/^[\s\uFEFF\xA0]+|[\s\uFEFF\xA0]+$/g, '');
    }

    function tidy(value) {
      return trimEnds(
        String(value || '')
        .replace(/\u00a0/g, ' ')
        .replace(/[ \t]+/g, ' ')
        .replace(/\n\s*\n+/g, '\n')
      );
    }

    function tooltipLabel(p) {
      var el = null;
      try {
        el = p.querySelector('[data-toggle="tooltip"][title]') || p.querySelector('[title]');
      } catch (e) {
        el = null;
      }
      return el ? tidy(el.getAttribute('title') || '') : '';
    }

    function splitInlineFieldLabels(value) {
      return value.replace(
        /(周数|校区|上课地点|教师|教学班组成|选课备注|总学时|学分)\s*[:：]/g,
        function (match, label, offset) {
          return (offset === 0 ? '' : '\n') + label + '：';
        }
      );
    }

    // 正方教务 (zftal) marks timetable cells with .timetable_con and puts the
    // field label in each icon's tooltip title. Its fields are floated/inline,
    // so plain innerText merges the name, weeks, room, teacher and hours into
    // one unreadable line. Rebuild one labelled line per field; several
    // .timetable_con blocks in the same cell are separate courses.
    function timetableBlocks(cell) {
      var containers;
      try {
        containers = cell.querySelectorAll('.timetable_con');
      } catch (e) {
        return [];
      }
      var blocks = [];
      for (var i = 0; i < containers.length; i++) {
        var container = containers[i];
        var lines = [];
        var titleEl = container.querySelector('.title');
        if (titleEl) {
          var title = tidy(titleEl.textContent);
          if (title) lines.push(title);
        }
        var paragraphs = container.querySelectorAll('p');
        for (var j = 0; j < paragraphs.length; j++) {
          var p = paragraphs[j];
          var value = tidy(p.innerText || p.textContent || '');
          if (!value) continue;
          var label = tooltipLabel(p).replace(/\s+/g, '');
          if (label && value.indexOf(label) !== 0) value = label + '：' + value;
          value = splitInlineFieldLabels(value);
          lines.push(value);
        }
        var block = tidy(lines.join('\n'));
        if (block) blocks.push(block);
      }
      return blocks;
    }

    function cellText(cell) {
      var blocks = timetableBlocks(cell);
      var value;
      if (blocks.length > 0) {
        value = blocks.join('\n\n');
      } else {
        value = trimEnds(
          (cell.innerText || cell.textContent || '')
            .replace(/\u00a0/g, ' ')
            .replace(/[ \t]+/g, ' ')
            .replace(/\n\s*\n+/g, '\n')
        );
      }
      if (value.length > 4000) value = value.slice(0, 4000);
      return value;
    }

    function collectDocument(doc) {
      if (!doc || visited > 80) return;
      visited++;
      var nodes;
      try {
        nodes = doc.querySelectorAll('table');
      } catch (e) {
        return;
      }
      for (var i = 0; i < nodes.length; i++) {
        var table = nodes[i];
        // Skip nested layout tables; the outermost table already contains their text.
        if (table.parentElement) {
          var parentTable = null;
          try {
            parentTable = table.parentElement.closest('table');
          } catch (e) {
            parentTable = null;
          }
          if (parentTable && parentTable !== table) continue;
        }
        var rows = [];
        for (var r = 0; r < table.rows.length && rows.length < 80; r++) {
          var row = table.rows[r];
          var cells = [];
          for (var c = 0; c < row.cells.length && cells.length < 30; c++) {
            var cell = row.cells[c];
            cells.push({
              text: cellText(cell),
              rowSpan: cell.rowSpan || 1,
              colSpan: cell.colSpan || 1
            });
          }
          rows.push(cells);
        }
        if (rows.length >= 2) {
          var tableText = '';
          try {
            tableText = table.innerText || table.textContent || '';
          } catch (e) {
            tableText = '';
          }
          var dayTokens = (tableText.match(/(?:星期|周|礼拜)[一二三四五六日天]/g) || []).length;
          var weekTokens = (tableText.match(/\d{1,2}\s*[-~—–至到]\s*\d{1,2}\s*周/g) || []).length;
          collected.push({
            score: dayTokens * 10 + weekTokens * 2 + Math.min(rows.length, 20),
            rows: rows
          });
        }
      }
      var frames;
      try {
        frames = doc.querySelectorAll('iframe');
      } catch (e) {
        frames = [];
      }
      for (var f = 0; f < frames.length; f++) {
        try {
          var frameDoc = frames[f].contentDocument;
          if (frameDoc) collectDocument(frameDoc);
        } catch (e) {
          // Cross-origin frame: the school's timetable page must be opened as the
          // top-level page for the in-app recognizer to see it.
        }
      }
    }

    collectDocument(document);
    collected.sort(function (a, b) { return b.score - a.score; });
    var tables = collected.slice(0, 8).map(function (item) { return { rows: item.rows }; });
    return JSON.stringify({
      title: document.title || '',
      url: String(location.href || ''),
      tables: tables
    });
  } catch (error) {
    return JSON.stringify({
      title: document.title || '',
      url: String(location.href || ''),
      tables: [],
      error: String(error)
    });
  }
})();
