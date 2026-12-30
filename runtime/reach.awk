# Prints the top-level items of Blood files that the function FROM needs, and nothing else: awk -v from=NAME -f reach.awk FILE..
# All files have one namespace, so a name stands for one item. A function counts only where it is called.
# `s` without its comments and texts. The code in a `${..}` of a text stays.
function code_of(s,    out, i, c, n, d, in_text, close_, deep, k, marks) {
    n = length(s); d = 0; in_text[0] = 0; deep[0] = 0
    for (i = 1; i <= n; i++) {
        c = substr(s, i, 1)
        if (in_text[d]) {
            if (c == "\\") i++
            else if (substr(s, i, length(close_[d])) == close_[d]) { i += length(close_[d]) - 1; d-- }
            else if (substr(s, i, 2) == "${") { i++; d++; in_text[d] = 0; deep[d] = 0; out = out " " }
            continue
        }
        if (substr(s, i, 2) == "//") { while (i <= n && substr(s, i, 1) != "\n") i++; out = out "\n"; continue }
        if (c == "'" && substr(s, i + 1, 1) == "\\") { i += 3; continue }
        if (c == "'" && substr(s, i + 2, 1) == "'") { i += 2; continue }
        if (c == "r" && match(substr(s, i, 9), /^r#+"/)) {
            marks = substr(s, i + 1, RLENGTH - 2)
            k = index(substr(s, i + RLENGTH), "\"" marks)
            i += RLENGTH + k + length(marks) - 1
            continue
        }
        if (c == "\"") { d++; in_text[d] = 1; close_[d] = substr(s, i, 3) == "\"\"\"" ? "\"\"\"" : "\""; i += length(close_[d]) - 1; out = out " "; continue }
        if (c == "{") deep[d]++
        if (c == "}" && deep[d]-- == 0 && d > 0) { d--; out = out " "; continue }
        out = out c
    }
    return out
}
function flush() { if (name != "") { text[name] = item; kind[name] = sort; order[++count] = name } item = ""; name = "" }
FNR == 1 { flush(); lead = "" }
/^namespace / { lead = ""; next }
# Inside of an item, no line starts with one of these.
/^(\/\/|@)/ { lead = lead $0 "\n"; next }
/^(pub |priv )?(linear )?(fn|struct|enum|const) / {
    flush()
    line = $0
    sub(/^(pub |priv )?(linear )?/, "", line)
    sort = line; sub(/ .*/, "", sort)
    name = line; sub(/^[a-z]+ /, "", name); sub(/[^A-Za-z_0-9].*/, "", name)
    item = lead; lead = ""
}
name != "" { item = item $0 "\n" }
END {
    flush()
    todo[1] = from; n = 1; seen[from] = 1
    for (i = 1; i <= n; i++) {
        rest = code_of(text[todo[i]])
        while (match(rest, /[A-Za-z_][A-Za-z_0-9]*/)) {
            word = substr(rest, RSTART, RLENGTH)
            before = RSTART > 1 ? substr(rest, RSTART - 1, 1) : ""
            after = substr(rest, RSTART + RLENGTH, 1)
            rest = substr(rest, RSTART + RLENGTH)
            if (!(word in kind) || word in seen || before == "." || kind[word] == "fn" && after != "(" && after != "<") continue
            seen[word] = 1
            todo[++n] = word
        }
    }
    for (i = 1; i <= count; i++) if (order[i] in seen) printf "\n%s", text[order[i]]
}
