#!/usr/bin/env python3
"""
Finds the app's UI texts in Kotlin code and wraps them in tr(...), and writes res/values/tr.xml.

  python3 -I tools/translations/tr.py scan     # list what would be wrapped / skipped
  python3 -I tools/translations/tr.py apply    # wrap in place and write core/logging/src/main/res/values/tr.xml
  python3 -I tools/translations/tr.py texts    # print the English texts (one JSON list) for translating

A text is "Copied %1$s" style when it had $templates: tr("Copied %1$s", cmd).
Keys: "t_" + FNV-1a-64 hex of the English, as Tr.key() in Kotlin.
"""
import json, os, re, sys

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
RES = os.path.join(ROOT, 'core/logging/src/main/res')
IMPORT = 'import com.codrutsoft.codysettings.core.logging.tr'

def key(text):
    h = 0xcbf29ce484222325
    for b in text.encode('utf-8'):
        h ^= b; h = (h * 0x100000001b3) & 0xFFFFFFFFFFFFFFFF
    return 't_' + format(h, 'x')

def files():
    out = []
    for base in ('app', 'core', 'feature'):
        for d, _, fs in os.walk(os.path.join(ROOT, base)):
            if '/build' in d or '/src/main/' not in d + '/' or '/shell' in d or '/test' in d:
                continue
            out += [os.path.join(d, f) for f in fs if f.endswith('.kt') and f != 'Tr.kt']
    return sorted(out)

# ---- Kotlin literal scanner -------------------------------------------------------------------------
def scan_literals(src):
    """Yields (start, end, parts) for each "..." literal outside comments; parts = list of ('t', text) / ('e', expr)."""
    i, n = 0, len(src)
    while i < n:
        c = src[i]
        if src.startswith('//', i):
            i = src.find('\n', i); i = n if i < 0 else i; continue
        if src.startswith('/*', i):
            j = src.find('*/', i + 2); i = n if j < 0 else j + 2; continue
        if src.startswith('"""', i):
            j = src.find('"""', i + 3); i = n if j < 0 else j + 3
            while i < n and src[i] == '"': i += 1
            continue
        if c == "'":
            j = i + 1
            while j < n and src[j] != "'":
                j += 2 if src[j] == '\\' else 1
            i = j + 1; continue
        if c == '"':
            start = i; i += 1; parts = []; buf = ''; ok = True
            while i < n and src[i] != '"':
                ch = src[i]
                if ch == '\\':
                    buf += src[i:i + 2]; i += 2; continue
                if ch == '$' and i + 1 < n and src[i + 1] == '{':
                    if buf: parts.append(('t', buf)); buf = ''
                    depth = 1; j = i + 2
                    while j < n and depth:
                        if src[j] == '{': depth += 1
                        elif src[j] == '}': depth -= 1
                        elif src[j] == '"':
                            ok = False  # nested literal: too complex, leave it
                            # skip nested string
                            k = j + 1
                            while k < n and src[k] != '"':
                                k += 2 if src[k] == '\\' else 1
                            j = k
                        j += 1
                    parts.append(('e', src[i + 2:j - 1])); i = j; continue
                if ch == '$' and i + 1 < n and (src[i + 1].isalpha() or src[i + 1] == '_'):
                    if buf: parts.append(('t', buf)); buf = ''
                    m = re.match(r'[A-Za-z_][A-Za-z0-9_]*', src[i + 1:])
                    parts.append(('e', m.group(0))); i += 1 + len(m.group(0)); continue
                if ch == '\n':
                    ok = False; break
                buf += ch; i += 1
            if buf: parts.append(('t', buf))
            end = i + 1
            yield start, end, parts, ok
            i = end; continue
        i += 1

# ---- What counts as UI text ------------------------------------------------------------------------
SHELLISH = re.compile(r'(settings (get|put|list|delete)|\bsvc |\bcmd |\bam (start|force)|\bpm |dumpsys|getprop|setprop|logcat|'
                      r'app_process|CLASSPATH|2>|>/dev|\|\||&&|\$\(|\bgrep\b|\bsed\b|\becho\b|\bawk\b|\bcut\b|\bwm |\bime |input keyevent|'
                      r'^\s*-[a-zA-Z]|\bservice call\b|\bstop adbd|\bfor \w+ in\b|^#|^@@|\bbmgr\b|\bcontent (query|call|insert)|\bmonkey\b|'
                      r'\bappops\b|\badb\b|^;|xmlns|<[a-z]|^settings \w+$|\bdevice_config\b|\bsu\b -c|\bnice\b|\bkill\b|\bchmod\b|\bls\b -)')
CTX_SKIP = re.compile(r'(ShizukuShell\.run|\.run\(|runDev\(|AppLog\.\w+\(|Log\.\w\(|getString\(|optString\(|optInt\(|optBoolean\(|optLong\(|'
                      r'optJSONArray\(|optJSONObject\(|getJSONArray\(|getJSONObject\(|getInt\(|getLong\(|getBoolean\(|\.put\(|\.has\(|startsWith\(|endsWith\(|'
                      r'contains\(|substringBefore\w*\(|substringAfter\w*\(|split\(|replace\(|removePrefix\(|removeSuffix\(|Regex\(|SKey\(|Intent\(|'
                      r'setAction\(|setClassName\(|putExtra\(|getStringExtra\(|getSystemService\(|setPackage\(|ComponentName\(|parse\(|'
                      r'Uri\.|\.equals\(|getIdentifier\(|getMethod\(|forName\(|getDeclared\w+\(|newPlainText\(|"\w+" to$|'
                      r'NavRequest\.\w+\(|startsWith|indexOf\(|lastIndexOf\(|trimStart\(|matches\(|toRegex|Settings\.\w+\.get\w+\(|'
                      r'Settings\.\w+\.put\w+\(|getPackageInfo\(|getApplicationInfo\(|setPrimaryClip|key\s*=\s*$|route\s*=\s*$|tag\s*=\s*$|'
                      r'mimeType|setType\(|addCategory\(|Toast\.makeText\(context, "Copied)')

SKIP_CALLS = re.compile(r'(^|\.)(ShizukuShell\.run|Shell\.run|runDev|exec|AppLog\.\w+|Log\.\w|contains|startsWith|endsWith|getString|'
                        r'opt\w+|get(Int|Long|Boolean|JSONArray|JSONObject)|put|has|Regex|SKey|Intent|setClassName|putExtra|'
                        r'getStringExtra|split|replace|substring\w*|removePrefix|removeSuffix|equals|getIdentifier|getMethod|'
                        r'forName|query|settingsAdb|startAsShell|setAction|ComponentName|parse|toUri|matches|indexOf|'
                        r'lastIndexOf|newPlainText|ensureLoaded|getSystemService|setPackage|addCategory|setType|'
                        r'helperCommand|log|getInstance|AppNavigator\.back|AppNavigator\.opened|kb|quote|getProperty|getprop|prop|setProp|write|writeExtra|writeMore|SystemLink|'
                        r'openSystemPage|Target\.\w+|resolve\w*|queryIntent\w*|checkSelfPermission|requestPermissions|'
                        r'getPackageInfo|getApplicationInfo|launch|Pattern\.compile|format|lines|trim|filter|first\w*|any|all|'
                        r'ofPattern|SimpleDateFormat|ShellResult)$')

# Names and brands that stay as they are in every language.
NO_TR = {'Google', 'Cloudflare', 'Quad9', 'AdGuard', 'Codrut', 'DefaultApps'}

def enclosing_call(src, start):
    """Name of the call whose argument list holds position start, e.g. 'AppLog.i' (string contents are skipped roughly)."""
    depth, i, lo = 0, start - 1, max(0, start - 600)
    while i >= lo:
        c = src[i]
        if c == ')': depth += 1
        elif c == '(':
            if depth == 0:
                m = re.search(r'([A-Za-z_][\w.]*)\s*$', src[max(0, i - 80):i])
                return m.group(1) if m else ''
            depth -= 1
        elif c in '{}' and depth == 0:
            return ''
        i -= 1
    return ''

def text_of(parts):
    return ''.join(p[1] for p in parts if p[0] == 't')

def is_ui(parts, before, after, call=''):
    t = text_of(parts)
    if call and SKIP_CALLS.search(call): return False
    if any('quote(' in p[1] or 'Shell.' in p[1] for p in parts if p[0] == 'e'): return False
    if '\\$' in t or '%' in t: return False
    if re.search(r'^\s*!?in\b', after): return False
    if re.search(r'\bin\s+(listOf|setOf|arrayOf)\([^)]*$', before): return False  # compared with Android's own names
    # Shell-like: templates with only lowercase words around them ("$tool uninstall $pkg").
    if any(p[0] == 'e' for p in parts) and not re.search(r'[A-Z]', t) and len(re.findall(r'[a-z]+', t)) <= 3 and not re.search(r'[.,:!?…]', t):
        return False
    if not re.search(r'[A-Za-z]{2,}', t): return False
    words = re.findall(r'[A-Za-z]+', t)
    if not words: return False
    full = ''.join(p[1] if p[0] == 't' else '$' for p in parts)
    if SHELLISH.search(full): return False
    if re.fullmatch(r'[a-z0-9_.:/\-$#=*?+\[\]\\|^(){}]*', full): return False        # keys, routes, packages, regex
    if re.fullmatch(r'[A-Za-z0-9_.$]+(\.[A-Za-z0-9_$]+)+', full): return False          # dotted identifiers
    if re.fullmatch(r'[A-Z0-9_]+', full): return False                                    # CONSTANT_KEYS, ok but 'NFC'/'SIM'/'USB' are UI
    if '/' in full and ' ' not in full: return False
    if re.match(r'^(android|com|org|androidx)\.', full): return False
    if re.search(r'^\s*->', after) or re.search(r'(==|!=|\bin)\s*$', before): return False
    if re.search(r'^\s*(==|!=)', after): return False
    if CTX_SKIP.search(before[-60:]): return False
    if t in NO_TR or re.search(r'listOf\("menu",[^)]*$|stack \+ $', before[-80:]): return False
    if 'LogLevel.' in before: return False
    if re.search(r'const\s+val\s+\w+\s*=\s*$', before) or re.search(r'@\w+\(\s*$', before): return False
    if re.search(r'^\s*\.(to(Regex|Uri)|let|split)', after): return False
    # No capital letter at all: keys, commands, search keywords. Kept only when clearly a sentence or a label piece.
    if not re.search(r'[A-Z]', t) and not re.search(r"·|'|’|[.…!?]\s*$", t): return False
    # Single lowercase word: usually a key ("wifi", "on"); real UI words are capitalized here.
    if ' ' not in full.strip() and full[:1].islower(): return False
    return True

def to_tr(parts):
    fmt, args = '', []
    for kind, v in parts:
        if kind == 't':
            fmt += v.replace('%', '%%')
        else:
            args.append(v); fmt += '%' + str(len(args)) + '$s'
    return fmt, args

def kotlin_literal(fmt):
    return '"' + fmt.replace('$', '\\$') + '"'

def unescape(s):
    return (s.replace('\\"', '"').replace("\\'", "'").replace('\\n', '\n').replace('\\t', '\t')
             .replace('\\$', '$').replace('\\\\', '\\'))

JOIN = re.compile(r'"((?:[^"\\\n$]|\\.)*)"\s*\+\s*\n\s*"((?:[^"\\\n$]|\\.)*)"')

def join_lines(src):
    while True:
        new = JOIN.sub(lambda m: '"' + m.group(1) + m.group(2) + '"', src)
        if new == src: return src
        src = new

def process(path, apply):
    src = open(path, encoding='utf-8').read()
    if apply: src = join_lines(src)
    else: src = join_lines(src)
    out, last, found, skipped, existing = [], 0, [], [], []
    for start, end, parts, ok in scan_literals(src):
        line_start = src.rfind('\n', 0, start) + 1
        before = src[line_start:start]
        after = src[end:end + 12]
        if before.lstrip().startswith('import ') or before.lstrip().startswith('package '): continue
        if re.search(r'(^|[^\w.])tr\($', before.rstrip()):
            if all(k == 't' for k, _ in parts): existing.append(unescape(text_of(parts)))
            continue
        if not is_ui(parts, before, after, enclosing_call(src, start)):
            continue
        if not ok:
            skipped.append(src[start:end]); continue
        fmt, args = to_tr(parts)
        found.append((unescape(fmt), src[start:end]))
        if apply:
            lit = kotlin_literal(fmt) if args else src[start:end]
            call = 'tr(' + lit + (', ' + ', '.join(args) if args else '') + ')'
            out.append(src[last:start]); out.append(call); last = end
    if apply and found:
        out.append(src[last:])
        new = ''.join(out)
        if IMPORT not in new:
            new = re.sub(r'(^|\n)(package [^\n]+\n)', lambda m: m.group(1) + m.group(2) + '\n' + IMPORT + '\n', new, count=1)
        open(path, 'w', encoding='utf-8').write(new)
    return found + [(e, None) for e in existing], skipped

def xml_escape(s):
    s = s.replace('&', '&amp;').replace('<', '&lt;').replace('>', '&gt;').replace('\\', '\\\\')
    s = s.replace('"', '\\"').replace("'", "\\'").replace('\n', '\\n')
    if s[:1] in '@?': s = '\\' + s
    return s

def write_xml(path, entries):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as f:
        f.write('<?xml version="1.0" encoding="utf-8"?>\n<!-- Generated by tools/translations/tr.py: the app\'s texts, keyed by a hash of the English. -->\n')
        f.write('<resources xmlns:tools="http://schemas.android.com/tools" tools:ignore="MissingTranslation,UnusedResources">\n')
        for en, text in entries:
            f.write('    <string name="%s" formatted="false">%s</string>\n' % (key(en), xml_escape(text)))
        f.write('</resources>\n')

def main():
    mode = sys.argv[1] if len(sys.argv) > 1 else 'scan'
    all_texts, total_skip = {}, 0
    for p in files():
        found, skipped = process(p, mode == 'apply')
        total_skip += len(skipped)
        for en, raw in found: all_texts[en] = True
        if mode == 'words':
            src = join_lines(open(p, encoding='utf-8').read())
            for start, end, parts, ok in scan_literals(src):
                raw = src[start:end]
                if not re.fullmatch(r'"[A-Z][A-Za-z0-9-]*"', raw): continue
                ls = src.rfind('\n', 0, start) + 1
                if not is_ui(parts, src[ls:start], src[end:end + 12], enclosing_call(src, start)): continue
                le = src.find('\n', end)
                print(os.path.basename(p), '|', enclosing_call(src, start), '|', src[ls:le].strip()[:140])
        if mode == 'compare':
            src = join_lines(open(p, encoding='utf-8').read())
            for start, end, parts, ok in scan_literals(src):
                ls = src.rfind('\n', 0, start) + 1; le = src.find('\n', end)
                before, after = src[ls:start], src[end:end + 12]
                if not re.search(r'[A-Z]', text_of(parts)): continue
                if re.search(r'^\s*(->|==|!=)', after) or re.search(r'(==|!=)\s*$', before):
                    print(os.path.relpath(p, ROOT) + ':' + str(src.count('\n', 0, start) + 1), src[ls:le].strip()[:150])
        if mode == 'scan':
            for en, raw in found:
                if raw is None: continue
                print('W', os.path.relpath(p, ROOT), raw[:100])
            for raw in skipped: print('S', os.path.relpath(p, ROOT), raw[:100])
    texts = sorted(all_texts)
    if mode == 'apply':
        write_xml(os.path.join(RES, 'values/tr.xml'), [(t, t) for t in texts])
    if mode == 'texts':
        print(json.dumps(texts, ensure_ascii=False, indent=0))
    print('texts:', len(texts), 'skipped (nested quotes):', total_skip, file=sys.stderr)

if __name__ == '__main__':
    main()
