--[[
  CyIME（自定义版）：九键里记住自己拼出来的字母串。
  九键点左边拼音栏把字母拼成 oioi 再按回车上屏，输入法把它记进用户目录的 cyime_en_memory.txt（和 26 键同一个文件，
  见 EnglishWordMemory.kt / ImeKeyRouter 回车那段）。这里在九键方案里读这个文件：
  - 中文九键按键完整匹配的词都放在首选之后，最近用的靠前；点过左栏固定的字母也要对上。
  - 按了 3 个键起、是记住的词的开头：放在前四个候选之后，最近打过的优先，最多两个。
  只有纯字母的词参与；无痕时输入法不写文件，这里也就没有新词。
--]]
local FILE = "/cyime_en_memory.txt"
local MAX_PREFIX = 2
local KEY = {}
for digit, letters in pairs({ ["2"] = "abc", ["3"] = "def", ["4"] = "ghi", ["5"] = "jkl",
                              ["6"] = "mno", ["7"] = "pqrs", ["8"] = "tuv", ["9"] = "wxyz" }) do
    for c in letters:gmatch(".") do KEY[c] = digit end
end

-- 英文九键（@letters）另读选词记录：点候选上屏的词，最近选的排最后（EnglishWordMemory.rememberT9Pick）。
local PICKS_FILE = "/cyime_t9_en_picks.txt"
local caches = {}

-- Newest last, letters (and apostrophes) only; re-read when the file changes (size plus its last bytes).
local function load_file(name)
    local dir = rime_api and rime_api.get_user_data_dir and rime_api.get_user_data_dir()
    if not dir then return {} end
    local cache = caches[name]
    if not cache then cache = { key = nil, words = {} }; caches[name] = cache end
    local f = io.open(dir .. name, "r")
    if not f then
        cache.key, cache.words = nil, {}
        return cache.words
    end
    local size = f:seek("end") or 0
    f:seek("set", math.max(0, size - 64))
    local key = size .. ":" .. (f:read("*a") or "")
    if key ~= cache.key then
        f:seek("set", 0)
        local words = {}
        for line in f:lines() do
            local w = line:match("^%s*(%a[%a']*)%s*$")
            if w and #w >= 2 and #w <= 40 then words[#words + 1] = w end
        end
        cache.key, cache.words = key, words
    end
    f:close()
    return cache.words
end

-- 回车记的字母串在前，选词记录在后（当作更新的）。
local function load_words(letters)
    local words = load_file(FILE)
    if not letters then return words end
    local picks = load_file(PICKS_FILE)
    if #picks == 0 then return words end
    local all = {}
    for _, w in ipairs(words) do all[#all + 1] = w end
    for _, w in ipairs(picks) do all[#all + 1] = w end
    return all
end

-- Does the word start with what was typed? A digit is any letter on that key, a letter must be that letter.
local function spelled_by(word, typed)
    word = word:gsub("'", "")
    if #word < #typed then return false end
    for i = 1, #typed do
        local t = typed:sub(i, i)
        local c = word:sub(i, i):lower()
        if t:match("%d") then
            if KEY[c] ~= t then return false end
        elseif t:lower() ~= c then
            return false
        end
    end
    return true
end

local function filter(input, env)
    local context = env.engine.context
    local seg = context.composition:back()
    local typed = seg and context.input:sub(seg.start + 1, seg._end):gsub("[' ]", "") or ""
    local letters = env.name_space == "letters"
    -- 英文九键（@letters）字母全点完也找；中文九键全是字母是拼好的拼音，不找。
    if #typed < 2 or #typed > 40 or not typed:match("^[%a2-9]+$") or
            (not letters and not typed:match("%d")) then
        for cand in input:iter() do yield(cand) end
        return
    end
    -- 给逐字母点出的拼法首位。只去掉完全相同的候选，保留不同大小写。
    local fixed = letters and #typed <= 32 and typed:match("^[a-z]+$") or nil
    if fixed then
        local literal = Candidate("cyime_en", seg.start, seg._end, fixed, "")
        literal.preedit = fixed
        yield(literal)
    end
    local function emit(cand)
        if cand.text ~= fixed then yield(cand) end
    end

    -- 设置里关了「选过的词排在前面」（英文九键）或「中文九键记住字母串」时不出记住的词。
    if (letters and context:get_option("_cyime_t9_en_picks_off")) or
            (not letters and context:get_option("_cyime_t9_letters_memory_off")) then
        for cand in input:iter() do emit(cand) end
        return
    end
    local words = load_words(letters)
    local exact, exact_texts, prefixes, seen = {}, {}, {}, {}
    for i = #words, 1, -1 do
        local w = words[i]
        local lw = w:lower()
        if w ~= fixed and not seen[lw] then
            seen[lw] = true
            if spelled_by(w, typed) then
                if #w:gsub("'", "") == #typed then
                    if not letters or #exact == 0 then
                        exact[#exact + 1] = w
                        exact_texts[w] = true
                    end
                elseif #typed >= 3 and #prefixes < MAX_PREFIX then
                    prefixes[#prefixes + 1] = w
                end
            end
        end
    end
    if #exact == 0 and #prefixes == 0 then
        for cand in input:iter() do emit(cand) end
        return
    end

    local inserted = {}
    local function make(text)
        inserted[text] = true
        local cand = Candidate("cyime_en", seg.start, seg._end, text, "")
        -- 编码栏照高亮候选的 preedit 显示；不给的话退回引擎原始输入（t'e'l'l、6464）。显示所按键对应的那几个字母。
        local shown, letters = "", 0
        for c in text:gmatch(".") do
            if letters >= #typed and c ~= "'" then break end
            shown = shown .. c
            if c ~= "'" then letters = letters + 1 end
        end
        cand.preedit = shown
        return cand
    end
    local index = 0
    local exact_at = 2
    for cand in input:iter() do
        -- 中文九键同名的词库项交给记忆排序，避免它抢在更新的同码词前面。
        if letters or not exact_texts[cand.text] then
            index = index + 1
            if letters and index == 1 and cand.text:match("^%a[%a%p ]*$") then exact_at = 1 end
            if index == exact_at then
                for _, w in ipairs(exact) do yield(make(w)) end
                exact = {}
            end
            if index == 5 then
                for _, w in ipairs(prefixes) do if not inserted[w] then yield(make(w)) end end
                prefixes = {}
            end
            if not inserted[cand.text] then emit(cand) end
        end
    end
    for _, w in ipairs(exact) do yield(make(w)) end
    for _, w in ipairs(prefixes) do if not inserted[w] then yield(make(w)) end end
end

return { func = filter }
