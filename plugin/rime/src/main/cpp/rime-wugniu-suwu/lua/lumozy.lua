-- lua/lumozy.lua —— 吳語拼音文輸入法（蘇滬混合腔羅馬字）核心組件
--
-- 由 wugniu_lumozy.schema.yaml 直接引用，弗需要在 rime.lua 裏向註冊：
--   lua_processor@*lumozy*case_processor   排在 speller 之前
--   lua_translator@*lumozy*apos_translator 排在 script_translator 之前
--   lua_filter@*lumozy*romazy_filter       排在 simplifier 之後
--
-- 原理（學昭明語 romanization_input 个做法）：
--   方案照常走漢字詞典（wugniu_suwu），script_translator 个候選
--   TEXT 是漢字、COMMENT 是帶聲調个原始音節碼（spelling_hints）。
--   過濾器拿 COMMENT 按正字法折成拼音文，擔 TEXT 搭佢互換：
--   輸出＝拼音文，註釋＝漢字。聲調搭小撇全從原始碼即時計算。
--
-- 句首自動大寫、詞間自動空格、誤按空格自動糾錯、標點前回吃空格
-- 均已交由小鳶輸入法宿主層實現，本組件專注於大小寫還原、正字法轉換
-- 以及 U+0027 小撇（'）參與輸入與選詞聯想。

local M = {}

-- ============ 大小寫與小撇精確輸入跟蹤 ============
-- orig_input 記錄用戶實際輸入串（保留大小寫與詞首/聲母後正字法小撇 '）。
-- expected_inp 記錄對應 Rime context.input 應該長啥樣。
-- orig_spans[k] = { s, e } 記錄 expected_inp 第 k 個字節對應 orig_input 的 [s, e] 區間。
-- 例：
--   輸入 'Ciba  → orig_input="'Ciba", expected_inp="ciba", orig_spans={{1,2},{3,3},{4,4},{5,5}}
--   輸入 m'ehau → orig_input="m'ehau", expected_inp="mehau", orig_spans={{1,2},{3,3},{4,4},{5,5},{6,6}}
local orig_input = ''
local expected_inp = ''
local orig_spans = {}

local function clear_tracking()
  orig_input = ''
  expected_inp = ''
  orig_spans = {}
end

local function rebuild_1to1(inp)
  orig_input = inp
  expected_inp = inp
  orig_spans = {}
  for i = 1, #inp do
    orig_spans[i] = { i, i }
  end
end

local function resync(inp)
  if inp == '' then
    clear_tracking()
  elseif inp == expected_inp and #orig_spans == #inp then
    return
  elseif #expected_inp > #inp and expected_inp:sub(1, #inp) == inp and #orig_spans >= #inp then
    expected_inp = inp
    for i = #inp + 1, #orig_spans do
      orig_spans[i] = nil
    end
    local last_e = orig_spans[#inp] and orig_spans[#inp][2] or #inp
    orig_input = orig_input:sub(1, last_e)
  else
    rebuild_1to1(inp)
  end
end

local function slice_orig(inp, start_0, end_0)
  if expected_inp == inp and #orig_spans == #inp
      and start_0 >= 0 and end_0 > start_0 and end_0 <= #inp then
    local sp_s = orig_spans[start_0 + 1]
    local sp_e = orig_spans[end_0]
    if sp_s and sp_e then
      return orig_input:sub(sp_s[1], sp_e[2])
    end
  end
  return inp:sub(start_0 + 1, end_0)
end

local function confirmed_pos(ctx)
  local ok, pos = pcall(function()
    return ctx.composition:toSegmentation():get_confirmed_position()
  end)
  if ok and type(pos) == 'number' then
    return pos
  end
  return 0
end

local function is_sonorant_initial(s)
  local l = s:lower()
  return l == 'm' or l == 'n' or l == 'l' or l == 'gn'
end

-- ============ 蘇滬混合腔拼音文正字法 ============
-- 詞首音節按聲母搭聲調決定小撇（一律 U+0027）：
--   調 1                          → 詞前加 '   雞排 ci1ba2 → 'ciba
--   聲母 m/n/l/gn 配調 3/5/7      → 聲母後加 ' 美好 me3hau3 → m'ehau
--   成音節鼻音 m/n/ng 配陰調      → 音節前加 ' 嗯 n3 → 'n
--   其餘（調 2/4/6/8 等）         → 弗標       作興 tsoq7shin1 → tsoqshin
-- 輸出弗帶聲調數字，詞內音節連寫，詞搭詞之間用空格。

local YIN = { [1] = true, [3] = true, [5] = true, [7] = true }
local MLG = { m = true, n = true, l = true, gn = true }

local function first_syllable(body, tone)
  if body == 'm' or body == 'n' or body == 'ng' then
    if YIN[tone] then return "'" .. body end
    return body
  end
  if tone == 1 then
    return "'" .. body
  end
  if tone == 3 or tone == 5 or tone == 7 then
    local ini = body:match('^gn') or body:match('^ng')
      or body:match('^gh') or body:match('^[a-z]')
    if MLG[ini] then
      local rest = body:sub(#ini + 1)
      if rest == '' then return "'" .. body end
      return ini .. "'" .. rest
    end
  end
  return body
end

-- forms: 無調字母數組（一組＝一個詞），tone1: 該詞首音節聲調
local function word_from_forms(forms, tone1)
  if #forms == 0 then return nil end
  forms[1] = first_syllable(forms[1], tone1)
  return table.concat(forms)
end

-- ============ u 韻變體音節 ============
-- 詞典原碼（左）→ 變體（右）。敲變體同樣出字，輸出保留變體字形：
-- 地圖 di6du2 敲 didu 出 didu，敲 didou 出 didou。
-- 輸入匹配靠 schema 裏向 derive/u/ou/、derive/wu/ghou/（基底方案自帶）。
local VARIANT = {
  wu = 'ghou', u = 'ou',
  tu = 'tou', thu = 'thou', du = 'dou',
  nu = 'nou', lu = 'lou',
  ku = 'kou', khu = 'khou', gu = 'gou', ngu = 'ngou', hu = 'hou',
  tsu = 'tsou', tshu = 'tshou', su = 'sou', zu = 'zou',
}

-- 拿敲入字母串 t 逐音節匹配：每只音節吃掉原式或者變體式个字母。
-- 成功返回逐音節採用式个數組；弗落返回 nil（輸出退回原式）。
local function match_variant(bare, t)
  local n = #bare
  local chosen = {}
  local function walk(i, pos)
    if i > n then return pos == #t + 1 end
    local s = bare[i]
    if t:sub(pos, pos + #s - 1) == s then
      chosen[i] = s
      if walk(i + 1, pos + #s) then return true end
    end
    local v = VARIANT[s]
    if v and t:sub(pos, pos + #v - 1) == v then
      chosen[i] = v
      if walk(i + 1, pos + #v) then return true end
    end
    return false
  end
  if not walk(1, 1) then return nil end
  return chosen
end

-- comment 形如 "beq7'sian1"（delimiter[0]＝撇號作音節分隔）。
-- 例外：字音表裏有幾條多字條目个碼弗按規範寫（音節之間嘸空格，
-- 例如 如何 naeq8han1、如何然 na6nen2），librime 會當佢一隻
-- 偽音節。此地按「字母＋末位聲調數字」重新切分，自動歸正成
-- 多音節——迭兩條就照詞个樣處理（naeqhan / nanen），弗必改詞典。
local function split_code(comment)
  local syls, cur = {}, ''
  for ch in comment:gmatch('.') do
    if ch == ' ' or ch == "'" then
      if cur ~= '' then
        syls[#syls + 1] = cur
        cur = ''
      end
    else
      cur = cur .. ch
      if ch:match('%d') then          -- 聲調數字＝音節結束
        syls[#syls + 1] = cur
        cur = ''
      end
    end
  end
  if cur ~= '' then syls[#syls + 1] = cur end
  return syls
end

local function is_code(comment)
  if comment == '' or comment:find("[^%a%d' ]") then return false end
  local syls = split_code(comment)
  if #syls == 0 then return false end
  for _, s in ipairs(syls) do
    if not s:match('^[a-z]+[1-8]$') then return false end
  end
  return true
end

-- ============ 全讀音展開（reverse db） ============
-- librime 个 DistinctTranslation 會擔同詞異碼个候選按文本去脫，
-- 同一個詞不管有幾套讀音編碼，到尾祇剩一碼到過濾器。
-- 所以此地用 reverse db 攞返原字（simplifier 之前）个全部讀音，
-- 按用戶實際敲入个字母逐字枚舉匹配个讀音組合，擔所有同輸入个
-- 拼音文寫法全部列出（弗單是首字同字母異調，還包括 fuzz/derive
-- 容差、u/ou 變體、後續音節个異讀）。
local rdb = nil
local rdb_failed = false
local readings_cache = {}

-- librime-lua 个 ReverseDb(file) 净照 user_data_dir 解析相对路径；
-- 安卓预编译免部署辰光 reverse.bin 摆拉 shared_data_dir/build 下，
-- 所以此地按候选路径逐个试：shared_data_dir/build 优先，再到
-- user_data_dir/build，并用一只必有个字验证真个读得着。
local function open_rdb()
  if rdb then return rdb end
  if rdb_failed then return nil end
  local paths, seen_p = {}, {}
  local function add(p)
    if p and p ~= '' and not seen_p[p] then
      seen_p[p] = true
      paths[#paths + 1] = p
    end
  end
  if type(rime_api) == 'table' then
    local ok_s, sd = pcall(function() return rime_api.get_shared_data_dir() end)
    if ok_s and sd and sd ~= '' then
      add(sd .. '/build/wugniu_suwu.reverse.bin')
    end
  end
  add('build/wugniu_suwu.reverse.bin')
  if type(rime_api) == 'table' then
    local ok_u, ud = pcall(function() return rime_api.get_user_data_dir() end)
    if ok_u and ud and ud ~= '' then
      add(ud .. '/build/wugniu_suwu.reverse.bin')
    end
  end
  for _, p in ipairs(paths) do
    local ok, db = pcall(ReverseDb, p)
    if ok and db then
      local ok_l, probe = pcall(function() return db:lookup('一') end)
      if ok_l and probe and probe ~= '' then
        rdb = db
        return rdb
      end
    end
  end
  rdb_failed = true
  log.warning('lumozy: reverse db 加載失敗，弗做全讀音展開 [' ..
    table.concat(paths, '; ') .. ']')
  return nil
end

local function char_readings(ch)
  local cached = readings_cache[ch]
  if cached then return cached end
  local list = {}
  if ch and ch ~= '' then
    local db = open_rdb()
    if db then
      local ok, v = pcall(function() return db:lookup(ch) end)
      if ok and v and v ~= '' then
        local seen = {}
        for s in v:gmatch('[^ ]+') do
          local b = s:gsub('[1-8]$', '')
          local tn = tonumber(s:match('[1-8]$') or '')
          if tn and b ~= '' and not seen[s] then
            seen[s] = true
            list[#list + 1] = { bare = b, tone = tn }
          end
        end
      end
    end
  end
  readings_cache[ch] = list
  return list
end

-- 音節个可敲拼寫集合：同 schema speller/algebra 一致（除脫簡拼 abbrev）。
-- 按規則順序逐輪作用於當前拼寫集合（同 librime Projection::Apply）。
local spell_cache = {}

local function spellings_for(bare)
  local cached = spell_cache[bare]
  if cached then return cached end
  local set = { [bare] = true }
  local list = { bare }
  local function apply(fn)
    local n = #list
    for i = 1, n do
      local r = fn(list[i])
      if r and r ~= '' and not set[r] then
        set[r] = true
        list[#list + 1] = r
      end
    end
  end
  -- fuzz/ts(h?)i/c$1i/
  apply(function(s)
    local r = s:gsub('tshi', 'chi'):gsub('tsi', 'ci')
    return r ~= s and r or nil
  end)
  -- fuzz/^(s|z)i/$1hi/
  apply(function(s)
    local p = s:sub(1, 2)
    if p == 'si' then return 'shi' .. s:sub(3) end
    if p == 'zi' then return 'zhi' .. s:sub(3) end
  end)
  -- fuzz/uoe/oe/, fuzz/woe/ghoe/
  apply(function(s) local r = s:gsub('uoe', 'oe'); return r ~= s and r or nil end)
  apply(function(s) local r = s:gsub('woe', 'ghoe'); return r ~= s and r or nil end)
  -- fuzz/aon/an/, fuzz/an/aon/
  apply(function(s) local r = s:gsub('aon', 'an'); return r ~= s and r or nil end)
  apply(function(s) local r = s:gsub('an', 'aon'); return r ~= s and r or nil end)
  -- fuzz/ieu/eu/
  apply(function(s) local r = s:gsub('ieu', 'eu'); return r ~= s and r or nil end)
  -- fuzz/(?<=[szhl])iu/i/
  apply(function(s) local r = s:gsub('([szhl])iu', '%1i'); return r ~= s and r or nil end)
  -- fuzz/mu/mo/
  apply(function(s) local r = s:gsub('mu', 'mo'); return r ~= s and r or nil end)
  -- fuzz/ueq/oq/, fuzz/weq/ghoq/
  apply(function(s) local r = s:gsub('ueq', 'oq'); return r ~= s and r or nil end)
  apply(function(s) local r = s:gsub('weq', 'ghoq'); return r ~= s and r or nil end)
  -- derive/u/ou/, derive/wu/ghou/
  apply(function(s) local r = s:gsub('u', 'ou'); return r ~= s and r or nil end)
  apply(function(s) local r = s:gsub('wu', 'ghou'); return r ~= s and r or nil end)
  -- fuzz/ae(?=q|h)/a/
  apply(function(s) local r = s:gsub('ae([qh])', 'a%1'); return r ~= s and r or nil end)
  -- fuzz/(?<=[szh])yu/y/
  apply(function(s) local r = s:gsub('([szh])yu', '%1y'); return r ~= s and r or nil end)
  -- derive/uen/un/
  apply(function(s) local r = s:gsub('uen', 'un'); return r ~= s and r or nil end)
  -- derive/^(c|j|gn|[csz]h)i(?=[aoue])/$1/
  apply(function(s)
    for _, p in ipairs({ 'gn', 'ch', 'sh', 'zh', 'c', 'j' }) do
      local pl = #p
      if s:sub(1, pl) == p and s:sub(pl + 1, pl + 1) == 'i' then
        local nxt = s:sub(pl + 2, pl + 2)
        if nxt ~= '' and nxt:match('[aoue]') then
          return p .. s:sub(pl + 2)
        end
      end
    end
  end)
  -- derive/^(.+)([iu])([aeou])([euonqh])$/$1$3$2$4/
  apply(function(s)
    if #s >= 4 then
      local c1 = s:sub(-3, -3)
      local c2 = s:sub(-2, -2)
      local c3 = s:sub(-1, -1)
      if c1:match('[iu]') and c2:match('[aeou]') and c3:match('[euonqh]') then
        return s:sub(1, #s - 3) .. c2 .. c1 .. c3
      end
    end
  end)
  spell_cache[bare] = list
  return list
end

local function utf8_chars(s)
  local out = {}
  for _, c in utf8.codes(s) do
    out[#out + 1] = utf8.char(c)
  end
  return out
end

-- 逐字枚舉所有讀音組合，要求拼寫首尾相接恰好等於敲入字母串 t。
-- counts 為分詞後每組字數；每組首音節按調類加小撇，組間空格。
local function expand_roms(chars, counts, t, max_results)
  local n = #chars
  if n == 0 then return {} end
  local opts = {}
  for i = 1, n do
    local rs = char_readings(chars[i])
    if #rs == 0 then return {} end
    local oi = {}
    for _, r in ipairs(rs) do
      oi[#oi + 1] = {
        bare = r.bare,
        tone = r.tone,
        spellings = spellings_for(r.bare),
      }
    end
    opts[i] = oi
  end
  local results, seen_r = {}, {}
  local tlen = #t
  local nodes, node_limit = 0, 50000
  local combo = {}
  local function emit()
    local parts = {}
    local start_i = 1
    for g = 1, #counts do
      local cnt = counts[g]
      local forms = {}
      for j = 1, cnt do
        local idx = start_i + j - 1
        local c = combo[idx]
        local f = c.bare
        if VARIANT[c.bare] == c.spelling then f = c.spelling end
        forms[j] = f
      end
      parts[#parts + 1] = word_from_forms(forms, combo[start_i].tone)
      start_i = start_i + cnt
    end
    local r = table.concat(parts, ' ')
    if not seen_r[r] then
      seen_r[r] = true
      results[#results + 1] = r
    end
  end
  local function dfs(i, pos)
    if #results >= max_results or nodes >= node_limit then return end
    nodes = nodes + 1
    if i > n then
      if pos == tlen + 1 then emit() end
      return
    end
    local oi = opts[i]
    for ri = 1, #oi do
      local r = oi[ri]
      local sp = r.spellings
      for si = 1, #sp do
        local s = sp[si]
        local sl = #s
        if pos + sl - 1 <= tlen and t:sub(pos, pos + sl - 1) == s then
          combo[i] = { bare = r.bare, tone = r.tone, spelling = s }
          dfs(i + 1, pos + sl)
          if #results >= max_results or nodes >= node_limit then return end
        end
      end
    end
  end
  dfs(1, 1)
  return results
end

-- ============ 大小寫還原 ============
-- 拿候選覆蓋个原大小寫輸入，按字母順序套到拼音文上；
-- 字母數對弗齊（簡拼等）就祇保首字母大寫。
local function apply_case(out, typed)
  if not typed or typed == '' then return out end
  local tl = {}
  for ch in typed:gmatch('%a') do tl[#tl + 1] = ch end
  if #tl == 0 then return out end
  local n_out = select(2, out:gsub('[a-z]', '%0'))
  if n_out == #tl then
    local i = 0
    return (out:gsub('[a-z]', function(c)
      i = i + 1
      if tl[i]:upper() == tl[i] then return c:upper() end
      return c
    end))
  end
  local first = typed:match('%a')
  if first and first:upper() == first then
    return (out:gsub('[a-z]', string.upper, 1))
  end
  return out
end

-- 組編中遇到半角標點鍵（除開小撇 ' 與數字/字母/空格）時，
-- 先自動確認當前詞上屏，再交還前端提交標點。
local PUNCT_KEYS = {
  [33] = true, [34] = true, [35] = true, [36] = true, [37] = true, [38] = true,
  [40] = true, [41] = true, [42] = true, [43] = true, [44] = true, [45] = true,
  [46] = true, [47] = true, [58] = true, [59] = true, [60] = true, [61] = true,
  [62] = true, [63] = true, [64] = true, [91] = true, [92] = true, [93] = true,
  [94] = true, [95] = true, [96] = true, [123] = true, [124] = true, [125] = true,
  [126] = true,
}

-- ============ 獨立撇號翻譯器 ============
-- 用戶單敲 U+0027 小撇（'）進入組編時提供候選「'」，
-- 後續再敲字母則無縫切換為詞首第 1 調小撇前綴聯想。
function M.apos_translator(input, seg, env)
  if input == "'" and seg:has_tag('lumozy_apos') then
    local c = Candidate('punct', seg.start, seg._end, "'", '')
    c.preedit = "'"
    yield(c)
  end
end

-- ============ 處理器：大小寫還原＋小撇輸入＋組編收尾 ============
-- 排拉 recognizer 之前（q/x 反查之前）、speller 之前
-- （大寫鍵必須先轉成小寫再進組編區）。
function M.case_processor(key, env)
  if key:release() or key:ctrl() or key:alt() or key:super() then
    return 2  -- kNoop
  end
  local mkc = key.keycode
  if mkc >= 0xFFE1 and mkc <= 0xFFEE then
    return 2  -- 修飾鍵本身不攔截
  end

  local ctx = env.engine.context
  if ctx:get_option('ascii_mode') then
    return 2
  end

  -- 註釋漢字恆用吳語漢字檔（開關已從菜單刪脫，此地強制開）
  if not ctx:get_option('varients_wy') then
    ctx:set_option('varients_wy', true)
  end

  local inp = ctx.input or ''
  resync(inp)

  -- 符號查詢（/xx）與 q/x 反查：原樣放行
  if inp:sub(1, 1) == '/' or inp:match("^q[a-z']*$") or inp:match('^[x][hspnz]*$') then
    return 2
  end

  local kc = key.keycode

  -- 退格鍵：精確退除附著在首音節或首字母上的正字法小撇
  if kc == 0xFF08 and inp ~= '' and ctx.caret_pos == #inp then
    if orig_input:sub(-1) == "'" and expected_inp:sub(-1) ~= "'" and #orig_spans > 0 then
      orig_input = orig_input:sub(1, -2)
      orig_spans[#orig_spans][2] = orig_spans[#orig_spans][2] - 1
      pcall(function() ctx:refresh_non_confirmed_composition() end)
      return 1
    elseif #expected_inp == 1 and orig_input:sub(1, 1) == "'" and expected_inp ~= "'" then
      orig_input = "'"
      expected_inp = "'"
      orig_spans = { { 1, 1 } }
      pcall(function()
        ctx:clear()
        ctx:push_input("'")
      end)
      return 1
    end
    return 2
  end

  -- U+0027 小撇鍵（未帶 Shift）：永遠參與拼音文輸入與選詞聯想
  if kc == 39 and not key:shift() then
    if ctx.caret_pos ~= #inp then
      return 2
    end
    if inp == '' then
      orig_input = "'"
      expected_inp = "'"
      orig_spans = { { 1, 1 } }
      pcall(function() ctx:push_input("'") end)
      return 1
    elseif inp == "'" then
      -- 連按兩次 '：先上屏當前 '，再開始新的 '
      pcall(function()
        ctx:confirm_current_selection()
        if ctx.input ~= '' then ctx:commit() end
      end)
      orig_input = "'"
      expected_inp = "'"
      orig_spans = { { 1, 1 } }
      pcall(function() ctx:push_input("'") end)
      return 1
    end

    local conf = confirmed_pos(ctx)
    local seg_orig = (conf == 0) and orig_input or slice_orig(inp, conf, #inp)
    if orig_input:sub(-1) == "'" then
      return 1  -- 忽略重複小撇
    end
    if is_sonorant_initial(seg_orig) and #orig_spans > 0 then
      -- 僅對詞首特定聲母 m'/n'/l'/gn'（陰調 3/5/7 變調用，如 m'ehau, gn'iu）附著小撇，不切斷 Rime 音節
      orig_input = orig_input .. "'"
      orig_spans[#orig_spans][2] = orig_spans[#orig_spans][2] + 1
      pcall(function() ctx:refresh_non_confirmed_composition() end)
      return 1
    end
    -- 吳語拼音文不用 ' 作詞中音節分隔符，詞中位置忽略
    return 1
  end

  -- 拉丁字母鍵（A-Z / a-z）
  local is_letter = (kc >= 65 and kc <= 90) or (kc >= 97 and kc <= 122)
  if is_letter then
    local is_upper = (kc >= 65 and kc <= 90)
      or ((key:shift() or key:caps()) and kc >= 97 and kc <= 122)
    local ch_low = string.lower(string.char(kc))
    local ch_orig = is_upper and string.upper(ch_low) or ch_low

    if inp == "'" then
      -- 從孤立小撇 "'" 無縫過渡成詞首 1 調小撇前綴（例如 'c / 'C）
      orig_input = "'" .. ch_orig
      expected_inp = ch_low
      orig_spans = { { 1, 2 } }
      pcall(function()
        ctx:clear()
        ctx:push_input(ch_low)
      end)
      return 1
    elseif ctx.caret_pos == #inp then
      orig_input = orig_input .. ch_orig
      expected_inp = expected_inp .. ch_low
      orig_spans[#orig_spans + 1] = { #orig_input, #orig_input }
      if is_upper then
        pcall(function() ctx:push_input(ch_low) end)
        return 1
      end
      return 2
    end
    return 2
  end

  -- 組編中遇到符號（非空格、非小撇、非數字、非退格回車）：確認當前詞後交給宿主處理標點
  if inp ~= '' and PUNCT_KEYS[kc] then
    pcall(function() ctx:confirm_current_selection() end)
    if (ctx.input or '') == '' then
      clear_tracking()
      return 0  -- kRejected：由宿主 Android 服務接收並處理標點回吃/自動空格
    end
    return 0
  end

  return 2
end

-- ============ 小撇候選分級匹配 ============
-- tier 1: 拼音文前綴精確吻合輸入（包含詞首/聲母後正字法小撇與字母順序）
-- tier 2: 簡拼/模糊拼寫但正字法小撇位置吻合
-- tier 0: 不符合小撇規則
local function apos_tier(r_lower, typed_lower, ortho_prefix)
  if not ortho_prefix then return 1 end
  local r_cmp = r_lower:gsub(' ', '')
  if r_cmp:sub(1, #typed_lower) == typed_lower then
    return 1
  end
  if r_cmp:sub(1, #ortho_prefix) == ortho_prefix then
    return 2
  end
  return 0
end

local function contains_cjk(s)
  if not s or s == '' then return false end
  local ok, found = pcall(function()
    for _, cp in utf8.codes(s) do
      if (cp >= 0x2E80 and cp <= 0x2FFF)
          or (cp >= 0x3400 and cp <= 0x4DBF)
          or (cp >= 0x4E00 and cp <= 0x9FFF)
          or (cp >= 0xF900 and cp <= 0xFAFF)
          or (cp >= 0x20000 and cp <= 0x3FFFF) then
        return true
      end
    end
    return false
  end)
  return ok and found == true
end

-- ============ 過濾器：漢字候選 ⇄ 拼音文互換 ============
-- 祇換 comment 恰是音節碼个候選；標點、反查（q/x 開頭）
-- 等原樣放行，漢字在非反查/符號查詢下永弗作為輸出文本。
-- 同文本同註釋个重複行去脫（代替 uniquifier——佢會拿同拼音文弗同漢字个兩行併掉）。
function M.romazy_filter(input, env)
  local ctx = env.engine.context
  local inp = ctx.input or ''
  resync(inp)

  local skip_all = inp:match("^q[a-z']+$") ~= nil
    or inp:match('^x[hspnz]+$') ~= nil
    or inp:sub(1, 1) == '/'
    or inp == "'"
  -- 註釋開關：有註釋＝拼音文＋漢字；無註釋＝淨拼音文，
  -- 拼音文相同个候選合併成一條
  local show_comment = true
  pcall(function()
    if ctx:get_option('lumozy_comment') then
      show_comment = false
    end
  end)

  -- 根據當前第一段輸入判定是否啓動詞首/聲母後小撇聯想優先排序
  local conf = confirmed_pos(ctx)
  local active_orig = (not skip_all and inp ~= '') and slice_orig(inp, conf, #inp) or ''
  local active_lower = active_orig:lower()
  local ortho_prefix = active_lower:match("^'")
    or active_lower:match("^gn'")
    or active_lower:match("^[mnl]'")

  local fallback = {}
  local FALLBACK_LIMIT = 30
  local NON_MATCH_LIMIT = 250
  local yielded_matches = 0
  local non_match_scanned = 0
  local passthrough = false

  local function emit_candidate(cand, tier)
    if not ortho_prefix or skip_all or passthrough then
      yield(cand)
      return
    end
    if tier >= 1 then
      yielded_matches = yielded_matches + 1
      yield(cand)
    else
      non_match_scanned = non_match_scanned + 1
      if #fallback < FALLBACK_LIMIT then
        fallback[#fallback + 1] = cand
      end
      if yielded_matches == 0 and non_match_scanned >= NON_MATCH_LIMIT then
        passthrough = true
        for _, fc in ipairs(fallback) do yield(fc) end
        fallback = {}
      end
    end
  end

  local seen = {}
  for cand in input:iter() do
    local code = cand.comment or ''
    if code == '' then
      local ok, g = pcall(function() return cand:get_genuine() end)
      if ok and g then code = g.comment or '' end
    end
    if not skip_all then
      code = code:gsub('%f[%a]don%f[^%a%d]', 'don2')
    end

    local typed_full = slice_orig(inp, cand.start, cand._end)
    local typed_lower = typed_full:lower()
    local cand_ortho = typed_lower:match("^'")
      or typed_lower:match("^gn'")
      or typed_lower:match("^[mnl]'")

    if not skip_all and (cand.text or '') == '%' and code == 'pheqsen' then
      local pe = typed_full ~= '' and typed_full or cand.preedit
      local k1 = '%\1pheqsen'
      if not seen[k1] then
        seen[k1] = true
        local c1 = Candidate(cand.type, cand.start, cand._end, '%',
                             (show_comment and 'pheqsen' or ''))
        c1.preedit = pe
        emit_candidate(c1, 0)
      end
      local r0 = 'pheqsen'
      local k2 = show_comment and (r0 .. '\1%') or r0
      if not seen[k2] then
        seen[k2] = true
        local tier = apos_tier(r0, typed_lower, cand_ortho)
        local r = apply_case(r0, typed_full)
        local seg_sep = (cand._end < #inp) and ' ' or ''
        local c2 = Candidate(cand.type, cand.start, cand._end, r .. seg_sep,
                             (show_comment and '%' or ''))
        c2.preedit = pe
        emit_candidate(c2, tier)
      end
    elseif skip_all or not is_code(code) then
      if not skip_all and contains_cjk(cand.text or '') then
        -- 吳語拼音文模式下（非反查/符號查詢）漢字永不作為輸出內容
      else
        local key = (cand.text or '') .. '\1' .. code
        if not seen[key] then
          seen[key] = true
          if inp == "'" and (cand.text or '') == "'" then
            yield(cand)
          else
            emit_candidate(cand, 0)
          end
        end
      end
    else
      local hanzi = cand.text
      local syls = split_code(code)
      local bare, tone = {}, {}
      for i, s in ipairs(syls) do
        bare[i] = s:gsub('[1-8]$', '')
        tone[i] = tonumber(s:match('[1-8]$') or '')
      end
      local t = (typed_full:gsub('[^%a]', '')):lower()
      local chosen = match_variant(bare, t)
      for i, b in ipairs(bare) do
        if not chosen or not chosen[i] then
          chosen = chosen or {}
          chosen[i] = b
        end
      end

      local counts = nil
      local target = cand
      local ok_g, genuine = pcall(function() return cand:get_genuine() end)
      if ok_g and genuine then target = genuine end
      local ok_s, sent = pcall(function() return target:to_sentence() end)
      if ok_s and sent then
        local ok_e, comps = pcall(function() return sent.entrys end)
        if ok_e and type(comps) == 'table' and #comps > 0 then
          local run, total, good = 0, 0, true
          counts = {}
          for _, comp in ipairs(comps) do
            local ok_t, ctext = pcall(function() return comp.text end)
            local n = (ok_t and ctext) and (utf8.len(ctext) or 0) or 0
            if n <= 0 then good = false; break end
            if n == 1 then
              run = run + 1
            else
              if run > 0 then counts[#counts + 1] = run; run = 0 end
              counts[#counts + 1] = n
            end
            total = total + n
          end
          if run > 0 then counts[#counts + 1] = run end
          if not good or total ~= #syls then counts = nil end
        end
      end
      if not counts then counts = { #syls } end

      local groups = {}
      local idx = 1
      for _, n in ipairs(counts) do
        local forms = {}
        for i = 1, n do forms[i] = chosen[idx + i - 1] end
        groups[#groups + 1] = { forms = forms, tone = tone[idx] }
        idx = idx + n
      end
      local function rom_of(gs)
        local parts = {}
        for _, g in ipairs(gs) do
          local forms = {}
          for i, f in ipairs(g.forms) do forms[i] = f end
          parts[#parts + 1] = word_from_forms(forms, g.tone)
        end
        return table.concat(parts, ' ')
      end
      local rom = #groups > 0 and rom_of(groups) or nil

      -- 全讀音展開：用 simplifier 之前个原字查 reverse db，
      -- 按敲入字母枚舉全部匹配个讀音組合，列出所有拼法。
      local roms = {}
      if rom then
        roms[#roms + 1] = rom
        local orig_text = hanzi
        if target and target ~= cand then
          local ok_t, gt = pcall(function() return target.text end)
          if ok_t and gt and gt ~= '' then orig_text = gt end
        end
        local chars = utf8_chars(orig_text or '')
        local aligned = (#chars == #syls and #chars > 0)
        if aligned then
          local total = 0
          for _, n in ipairs(counts) do total = total + n end
          local use_counts = (total == #chars) and counts or { #chars }
          local have = { [rom] = true }
          for _, r in ipairs(expand_roms(chars, use_counts, t, 64)) do
            if r ~= '' and not have[r] then
              have[r] = true
              roms[#roms + 1] = r
            end
          end
          -- 簡拼等弗係完整拼寫个輸入：照舊按首字補異調
          if #roms == 1 then
            for _, rd in ipairs(char_readings(chars[1])) do
              if rd.bare == bare[1] and rd.tone ~= tone[1] then
                local g2 = {}
                for i, g in ipairs(groups) do g2[i] = g end
                g2[1] = { forms = groups[1].forms, tone = rd.tone }
                local r2 = rom_of(g2)
                if r2 and not have[r2] then
                  have[r2] = true
                  roms[#roms + 1] = r2
                end
              end
            end
          end
        end
      end

      local seg_sep = (cand._end < #inp) and ' ' or ''
      for _, r in ipairs(roms) do
        local key = show_comment and (r .. '\1' .. hanzi) or r
        if not seen[key] then
          seen[key] = true
          local tier = apos_tier(r:lower(), typed_lower, cand_ortho)
          r = apply_case(r, typed_full)
          local nc = Candidate(cand.type, cand.start, cand._end,
                               r .. seg_sep,
                               (show_comment and hanzi or ''))
          if typed_full and typed_full ~= '' then
            nc.preedit = typed_full
          else
            nc.preedit = cand.preedit
          end
          emit_candidate(nc, tier)
        end
      end
      if not rom and not contains_cjk(cand.text or '') and not seen[(cand.text or '') .. '\1' .. hanzi] then
        seen[(cand.text or '') .. '\1' .. hanzi] = true
        emit_candidate(cand, 0)
      end
    end
  end

  if ortho_prefix and not skip_all and not passthrough then
    for _, fc in ipairs(fallback) do
      yield(fc)
    end
  end
end

return M
