/*
[INPUT]: 本地项目与评审 API、dashboard.js 和 report.js
[OUTPUT]: 项目总览与删除、侧栏折叠、文件树导航与双行号差异预览、确认发送、任务状态与用量
[POS]: 工作台交互
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
const $ = id => document.getElementById(id)
$('add').onclick = () => $('repo').showModal()
if ($('first')) {
    $('first').onclick = $('add').onclick
}
document.querySelectorAll('.close').forEach(button => {
    button.onclick = () => button.closest('dialog').close()
})

async function request(url, body) {
    const response = await fetch(url, body === undefined ? {} : {
        method: 'POST', headers: {'X-Prism': '1'}, body
    })
    if (!response.ok) {
        throw Error(response.status === 400 ? await response.text() : '请求失败，请检查服务连接')
    }
    return response.headers.get('content-type')?.includes('json') ? response.json() : response.text()
}

$('register').onsubmit = async event => {
    event.preventDefault()
    try {
        const id = await request('/projects', new URLSearchParams({path: $('path').value}))
        location.href = '/?project=' + id
    } catch (e) {
        $('error').textContent = e.message
    }
}

const project = $('project')
function stylePicker(select) {
    if (!('HTMLSelectedContentElement' in window)) {
        return
    }
    const trigger = document.createElement('button')
    trigger.type = 'button'
    trigger.append(document.createElement('selectedcontent'))
    select.prepend(trigger)
}
stylePicker(project)
const selected = new URLSearchParams(location.search).get('project')
if ([...project.options].some(o => o.value === selected)) {
    project.value = selected
}
project.onchange = () => location.href = project.value ? '/?project=' + project.value : '/'
const home = !project.value
$('board').hidden = !home
if (document.querySelector('main')) {
    document.querySelector('main').hidden = home
}
$('overview').hidden = $('add').hidden = home
if (home) {
    document.title = 'CodePrism · 工作台'
}
const root = '/projects/' + project.value
let version = 0
let preview
let stream
let download

function reset() {
    stream?.close()
    $('findings').replaceChildren()
    $('actions').replaceChildren()
    if (download) {
        URL.revokeObjectURL(download)
    }
    $('download').hidden = true
    $('alert').hidden = true
    $('review').disabled = true
    $('diff').replaceChildren()
    $('stats').textContent = ''
    document.querySelector('article').hidden = true
    $('compare').hidden = true
    $('files').replaceChildren()
    $('treeSearch').value = ''
    drawTree()
    preview = null
    return ++version
}

function fail(e) {
    $('alert').textContent = e.message
    $('alert').hidden = false
}

function line(tag, text, style = '') {
    const node = document.createElement(tag)
    node.textContent = text
    node.className = style
    return node
}

function render(patch) {
    $('diff').replaceChildren()
    $('files').replaceChildren(new Option('跳转文件', ''))
    stylePicker($('files'))
    if (!patch) {
        $('diff').append(line('p', '没有可展示的差异'))
        return
    }
    let filename, oldLine, newLine, code, added = 0, deleted = 0, count = 0, inHunk = false
    for (const row of patch.split('\n')) {
        if (row.startsWith('diff --git ')) {
            const file = document.createElement('details')
            file.open = ++count <= 5
            filename = row.slice(11).split(' b/').pop()
            const pre = document.createElement('pre')
            code = line('div', '', 'code')
            pre.append(code)
            file.append(line('summary', filename), pre)
            if (/\.(md|markdown)$/i.test(filename)) {
                addDocumentPreview(file, code)
            }
            $('diff').append(file)
            const link = new Option(filename, String(count - 1))
            $('files').add(link)
            inHunk = false
        } else if (code) {
            const hunk = row.match(/^@@ -(\d+)(?:,\d+)? \+(\d+)(?:,\d+)? @@/)
            if (hunk) {
                oldLine = Number(hunk[1])
                newLine = Number(hunk[2])
                inHunk = true
                code.append(line('div', row, 'hunk'))
                continue
            }
            if (!inHunk || !/^[ +\-]/.test(row)) {
                if (row && !/^(index |--- |\+\+\+ |\\ No newline)/.test(row)) {
                    code.append(line('div', row, 'diff-note'))
                }
                continue
            }
            const addition = row[0] === '+'
            const removal = row[0] === '-'
            const entry = line('div', '', 'diff-row')
            if (addition) {
                entry.classList.add('plus')
                added++
            }
            if (removal) {
                entry.classList.add('minus')
                deleted++
            } else {
                entry.dataset.file = filename
                entry.dataset.number = newLine
            }
            entry.append(
                line('span', addition ? '' : oldLine++, 'gutter'),
                line('span', removal ? '' : newLine++, 'gutter'),
                line('span', row[0], 'marker'),
                line('span', row.slice(1))
            )
            code.append(entry)
        }
    }
    drawTree()
    $('stats').textContent = count + ' 个文件   +' + added + '  −' + deleted
}

function item(title, meta, action) {
    const button = line('button', title)
    button.append(line('small', meta))
    button.onclick = () => {
        document.querySelector('#items .selected')?.classList.remove('selected')
        button.classList.add('selected')
        $('title').textContent = title
        $('meta').textContent = meta
        action()
    }
    $('items').append(button)
}

async function compare(target, commits, base = '') {
    const token = reset()
    $('compare').hidden = target === 'worktree'
    $('base').replaceChildren(new Option('父提交', ''))
    stylePicker($('base'))
    for (const c of commits) {
        if (c.sha !== target) {
            $('base').add(new Option(c.sha.slice(0, 7) + ' ' + c.subject, c.sha))
        }
    }
    if (target.startsWith('branch:')) {
        $('base').options[0].remove()
        for (const o of $('base').options) o.textContent = o.value
    }
    if (target !== 'worktree' && !target.startsWith('branch:')) {
        $('base').add(new Option('输入其他提交 SHA…', 'custom'))
        if (base && !commits.some(c => c.sha === base)) {
            $('base').add(new Option(base, base))
        }
    }
    $('base').value = base
    $('base').onchange = () => {
        let next = $('base').value
        if (next === 'custom') {
            next = prompt('输入基准提交的完整 SHA')?.trim()
            if (!next) {
                $('base').value = base;
                return
            }
        }
        compare(target, commits, next)
    }
    try {
        const params = new URLSearchParams({target, base})
        const patch = await request(root + '/diff?' + params)
        if (token !== version) {
            return
        }
        render(patch)
        preview = {target, base, patch}
        $('review').disabled = !patch
    } catch (e) {
        if (version === token) {
            fail(e)
        }
    }
}

const states = {PARTIAL: '部分完成', CANCELLED: '已取消', PENDING: '排队中', RUNNING: '评审中', SUCCESS: '评审完成', FAILED: '评审失败'}

async function detail(id) {
    const token = reset()
    try {
        const data = await request('/reviews/' + id)
        if (token !== version) {
            return
        }
        document.querySelector('article').hidden = false
        $('state').textContent = states[data.status]
        $('output').textContent = data.report || (data.status === 'CANCELLED' ? '任务已取消' : '正在等待模型响应…')
        render(data.patch)
        if (!['PENDING', 'RUNNING'].includes(data.status)) {
            button($('actions'), data.status === 'PARTIAL' ? '重新评审全部变更' : '重新评审', async () => {
                if (confirm('将重新发送原先选中的全部差异和上下文，进行整体评审。继续吗？')) {
                    load(true, await request('/reviews/' + id + '/retry', ''))
                }
            })
            $('actions').append(line('span', ' ' + (data.parameters || data.model) + ' · ' + (data.status === 'FAILED' && !data.tokens ? '未记录用量' : data.tokens + ' tokens') + (data.retry_of ? ' · 来自 #' + data.retry_of : '')))
        }
        if (data.status === 'FAILED') {
            $('output').textContent += '\n' + data.coverage.replace(/diff --git a\/.*? b\//g, '') + data.skipped
        }
        if (data.report && ['SUCCESS', 'PARTIAL'].includes(data.status)) {
            $('output').replaceChildren(renderReport(data))
            const picker = document.createElement('select')
            picker.setAttribute('aria-label', '对照历史评审')
            picker.add(new Option('选择对照报告', ''))
            for (const r of await request(root + '/reviews')) {
                if (r.id !== id && ['SUCCESS', 'PARTIAL'].includes(r.status))
                    {
                    picker.add(new Option('#' + r.id + ' · ' + r.revision.slice(0, 10) + (r.score == null ? ' · 部分完成' : ' · ' + r.score + ' 分'), r.id))
                }
            }
            if (version !== token) {
                return
            }
            picker.onchange = async () => {
                const selected = picker.value
                $('output').replaceChildren(renderReport(data))
                if (!selected) {
                    return
                }
                try {
                    const previous = await request('/reviews/' + selected)
                    if (version === token && picker.value === selected)
                        {
                        $('output').append(line('h2', '对照报告 #' + selected), renderReport(previous, true))
                    }
                } catch (e) {
                    if (version === token) {
                        fail(e)
                    }
                }
            }
            if (picker.options.length > 1) {
                stylePicker(picker)
                $('actions').append(picker)
            }
        }
        for (const issue of data.issues) showIssue(issue)
        const issueId = new URLSearchParams(location.search).get('issue')
        if (issueId) {
            $('issue-' + issueId)?.scrollIntoView({block: 'center'})
        }
        if (['RUNNING', 'PENDING'].includes(data.status)) {
            button($('actions'), '取消任务', async () => {
                await request('/reviews/' + id + '/cancel', '');
                load(true, id)
            })
            stream = new EventSource('/reviews/' + id + '/events')
            stream.onmessage = e => {
                if (token !== version) {
                    return
                }
                const update = JSON.parse(e.data)
                $('state').textContent = states[update.status] + ' · ' + update.done + '/' + update.total + ' 批'
                if (!['PENDING', 'RUNNING'].includes(update.status)) {
                    load(true, id)
                }
            }
            stream.onerror = () => {
                if (token === version) {
                    fail(Error('进度连接中断，正在重连'))
                }
            }
        } else if (['SUCCESS', 'PARTIAL'].includes(data.status)) {
            download = URL.createObjectURL(new Blob([data.report], {type: 'text/markdown'}))
            $('download').href = download
            $('download').download = 'CodePrism-' + id + '.md'
            $('download').hidden = false
        }
    } catch (e) {
        if (token === version) {
            fail(e)
        }
    }
}

async function load(history = false, focus = null) {
    const token = reset()
    $('issues').classList.remove('active')
    $('pager').hidden = history
    $('refs').hidden = history
    $('search').value = ''
    $('items').replaceChildren()
    $('title').textContent = '正在加载…'
    $('meta').textContent = ''
    $('changes').classList.toggle('active', !history)
    $('reports').classList.toggle('active', history)
    $('branch').hidden = history
    try {
        if (history) {
            const tasks = await request(root + '/reviews')
            if (version !== token) {
                return
            }
            let index = 0
            tasks.forEach((task, i) => {
                if (task.id === focus) {
                    index = i
                }
                item('#' + task.id + ' · ' + states[task.status] + ' · ' + task.revision.slice(0, 8),
                    task.model + ' · ' + new Date(task.created_at).toLocaleString(), () => detail(task.id))
            })
            if (!tasks.length) {
                $('title').textContent = '暂无评审记录'
            } else {
                $('items').children[index].click()
            }
        } else {
            const branch = $('branch').value || 'HEAD'
            const data = await request(root + '?branch=' + encodeURIComponent(branch) + '&page=' + page)
            if (version !== token) {
                return
            }
            $('branch').replaceChildren(new Option('当前版本 · HEAD', 'HEAD'))
            stylePicker($('branch'))
            $('page').textContent = '第 ' + (page + 1) + ' 页'
            $('prev').disabled = !page
            $('next').disabled = data.commits.length < 60
            refs = data.branches
            data.branches.forEach(b => $('branch').add(new Option(b, b)))
            $('branch').value = branch
            if (!managed && branch === 'HEAD') {
                item('工作区变更', '暂存、未暂存和新增文件', () => compare('worktree', []))
            }
            data.commits.forEach(c => item(c.subject, c.sha.slice(0, 7) + ' · ' + c.author + ' · ' + c.date,
                () => compare(c.sha, data.commits)))
            if (!data.commits.length) {
                $('title').textContent = '本页没有更多提交'
            }
            $('items').children[!managed && branch === 'HEAD' ? 1 : 0]?.click()
        }
    } catch (e) {
        if (token === version) {
            $('title').textContent = '加载失败'
            fail(e)
        }
    }
}

let refs = [], page = 0, managed = false
if (project.value) {
    $('branch').onchange = $('changes').onclick = () => load()
    $('reports').onclick = () => load(true)
    $('review').onclick = () => {
        $('selection').replaceChildren()
        preview.patch.split(/(?=^diff --git )/m).forEach((part, i) => {
            const name = part.split('\n')[0].slice(11).split(' b/').pop()
            const label = line('label', name)
            const box = document.createElement('input')
            box.type = 'checkbox'
            box.value = i
            box.disabled = part.includes('Binary files ')
            box.checked = !box.disabled && !/(^|\/)\.env|lock\b|\.min\.|(^|\/)(dist|target|build)\//.test(name)
            if (box.disabled) {
                label.append(' · 二进制，跳过')
            }
            label.prepend(box)
            $('selection').append(label)
        })
        $('confirm').showModal()
    }
    $('send').onclick = async () => {
        $('confirm').close()
        const token = version
        $('review').disabled = true
        const body = {...preview, files: [...document.querySelectorAll('#selection :checked')].map(b => Number(b.value)), deep: $('deep').checked, guidelines: $('guide').checked}
        try {
            const res = await fetch(root + '/reviews', {method: 'POST', headers: {'X-Prism': '1', 'Content-Type': 'application/json'}, body: JSON.stringify(body)})
            if (!res.ok) {
                throw Error(res.status === 400 ? await res.text() : '评审请求失败')
            }
            if (token === version) {
                load(true, await res.json())
            }
        } catch (e) {
            if (token === version) {
                fail(e);
                $('review').disabled = false
            }
        }
    }
    const task = Number(new URLSearchParams(location.search).get('task'))
    $('prev').onclick = () => {
        page--;
        load()
    }
    $('next').onclick = () => {
        page++;
        load()
    }
    $('branch').onchange = () => {
        page = 0;
        load()
    }
    if (task) {
        load(true, task)
    }
    request(root + '/info').then(data => {
        managed = data.managed
        $('identity').textContent = [data.language, ...data.build, data.branch, data.remote].filter(Boolean).join(' · ')
        $('projectName').value = data.name
        $('description').value = data.description
        if (data.preferred_branch !== 'HEAD') {
            $('branch').add(new Option(data.preferred_branch, data.preferred_branch, true, true))
        }
        $('info').onclick = () => {
            for (const [key, source] of [['preferredBranch', 'branch']]) {
                $(key).replaceChildren(...Array.from($(source).options, option => option.cloneNode(true)))
                stylePicker($(key))
                $(key).value = $(source).value
            }
            $('preferences').showModal()
        }
        $('saveProject').onclick = async () => {
            const result = await postJson(root + '/info', {
                name: $('projectName').value, description: $('description').value,
                branch: $('preferredBranch').value
            })
            if (result) {
                location.href = '/?project=' + project.value
            } else {
                $('identity').textContent = '保存失败，请检查项目名'
            }
        }
        if (!task) {
            load()
        }
    }).catch(fail)
}

function button(parent, text, action) {
    const b = line('button', text)
    b.onclick = () => Promise.resolve(action()).catch(fail)
    parent.append(b)
}

function showIssue(issue) {
    const card = issueCard(issue)
    card.id = 'issue-' + issue.id
    const select = document.createElement('select')
    const states = {OPEN: '待确认', CONFIRMED: '已确认', FIXED: '已修复', IGNORED: '已忽略', FALSE_POSITIVE: '误报'}
    for (const key in states) select.add(new Option(states[key], key))
    select.setAttribute('aria-label', '问题状态')
    select.value = issue.state
    stylePicker(select)
    select.onchange = async () => {
        select.disabled = true
        try {
            await request('/issues/' + issue.id + '?state=' + select.value, '')
            issue.state = select.value
        } catch (e) {
            select.value = issue.state;
            fail(e)
        } finally {
            select.disabled = false
        }
    }
    card.append(select)
    const anchor = [...document.querySelectorAll('#diff [data-number]')].find(el => el.dataset.file === issue.file && Number(el.dataset.number) === issue.line)
    if (anchor) {
        anchor.closest('details').open = true
        anchor.after(card)
    } else {
        $('findings').append(card)
    }
}

$('overview').onclick = () => location.href = '/'

function removeProject(id, name) {
    $('removeName').textContent = name
    $('removeError').textContent = ''
    $('removeYes').onclick = async () => {
        $('removeYes').disabled = true
        try {
            await request('/projects/' + id + '/delete', '')
            location.replace('/')
        } catch (e) {
            $('removeError').textContent = e.message
            $('removeYes').disabled = false
        }
    }
    $('remove').showModal()
}

$('removeProject').onclick = () => removeProject(project.value, project.selectedOptions[0].textContent)

if (home) {
    dashboard().catch(e => {
        $('boardError').hidden = false
        $('boardError').textContent = e.message
    })
}
document.body.classList.toggle('dark', localStorage.prismTheme === 'dark')
$('theme').onclick = () => localStorage.prismTheme = document.body.classList.toggle('dark') ? 'dark' : 'light'
if (project.value) {
    $('search').oninput = () => {
        for (const b of $('items').children) b.hidden = !b.textContent.toLowerCase().includes($('search').value.toLowerCase())
    }
    $('issues').onclick = async () => {
        const token = reset()
        $('items').replaceChildren()
        $('search').value = ''
        $('pager').hidden = $('branch').hidden = $('refs').hidden = true
        $('title').textContent = '评审问题'
        $('meta').textContent = '选择问题查看对应评审'
        for (const b of document.querySelectorAll('nav button')) b.classList.toggle('active', b.id === 'issues')
        try {
            const list = await request(root + '/issues')
            if (token !== version) {
                return
            }
            if (!list.length) {
                $('items').append(line('p', '暂无问题'))
            }
            for (const i of list) item(i.title, i.severity + ' · ' + i.state + ' · ' + i.file, () => detail(i.review_id))
        } catch (e) {
            fail(e)
        }
    }
    $('fetch').onclick = async () => {
        $('fetch').disabled = true
        try {
            await request(root + '/fetch', '');
            load()
        } catch (e) {
            fail(e)
        } finally {
            $('fetch').disabled = false
        }
    }
    $('branches').onclick = () => {
        const branch = $('branch').value
        const base = refs.find(b => b !== branch)
        if (branch === 'HEAD' || !base) {
            return fail(Error('请选择目标分支，并确保仓库有另一条分支'))
        }
        $('title').textContent = '分支比较 · ' + branch
        $('meta').textContent = '从共同祖先到目标分支'
        compare('branch:' + branch, refs.filter(b => b !== branch).map(b => ({sha: b, subject: b})), base)
    }
    $('files').onchange = () => jumpFile($('files').value)
    $('treeSearch').oninput = drawTree
    $('foldTree').onclick = () => {
        const folders = $('tree').querySelectorAll('details')
        const open = !$('tree').querySelector('details[open]')
        for (const folder of folders) folder.open = open
    }
    $('tree').addEventListener('toggle', () => {
        $('foldTree').textContent = $('tree').querySelector('details[open]') ? '全部折叠' : '全部展开'
    }, true)
    const divider = $('splitter')
    const pane = $('treePane')
    const sidebar = document.querySelector('main > aside')
    const toggle = document.createElement('button')
    toggle.id = 'sidebarToggle'
    toggle.type = 'button'
    toggle.title = '收起侧栏'
    toggle.setAttribute('aria-label', toggle.title)
    toggle.setAttribute('aria-expanded', 'true')
    toggle.innerHTML = `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round" stroke-linecap="round" aria-hidden="true">
        <rect x="2.5" y="3.5" width="19" height="17" rx="3"/>
        <path d="M9 4v16m8-11-3 3 3 3"/>
      </svg>`
    sidebar.prepend(toggle)
    toggle.onclick = () => {
        const collapsed = sidebar.classList.toggle('collapsed')
        toggle.setAttribute('aria-expanded', String(!collapsed))
        toggle.title = collapsed ? '展开侧栏' : '收起侧栏'
        toggle.setAttribute('aria-label', toggle.title)
        restoreWidth()
    }

    function resizeTree(width) {
        const max = Math.max(180, Math.min(720, pane.parentElement.clientWidth - sidebar.offsetWidth - divider.offsetWidth - 420))
        const size = Math.round(Math.min(max, Math.max(180, width)))
        pane.style.width = size + 'px'
        divider.setAttribute('aria-valuemin', 180)
        divider.setAttribute('aria-valuemax', max)
        divider.setAttribute('aria-valuenow', size)
    }

    const restoreWidth = () => resizeTree(Number(localStorage.prismTreeWidth) || 320)
    restoreWidth()
    window.addEventListener('resize', restoreWidth)
    divider.onpointerdown = e => {
        if (e.button !== 0) {
            return
        }
        divider.setPointerCapture(e.pointerId)
        const start = e.clientX - pane.offsetWidth
        divider.onpointermove = move => resizeTree(move.clientX - start)
    }
    divider.onlostpointercapture = () => {
        divider.onpointermove = null
        localStorage.prismTreeWidth = pane.offsetWidth
    }
    divider.ondblclick = () => {
        localStorage.removeItem('prismTreeWidth')
        restoreWidth()
    }
    divider.onkeydown = e => {
        if (!['ArrowLeft', 'ArrowRight'].includes(e.key)) {
            return
        }
        e.preventDefault()
        resizeTree(pane.offsetWidth + (e.key === 'ArrowRight' ? 16 : -16))
        localStorage.prismTreeWidth = pane.offsetWidth
    }
    $('layout').onclick = () => {
        $('layout').textContent = $('diff').classList.toggle('split') ? '统一视图' : '左右分栏'
    }
    document.addEventListener('keydown', e => {
        if (e.target.matches('input,select,textarea') || document.querySelector('dialog[open]')) {
            return
        }
        if (!['j', 'k', 'n', 'p'].includes(e.key)) {
            return
        }
        const nodes = [...document.querySelectorAll('jk'.includes(e.key) ? '#diff summary' : '.issue')]
        const next = 'jn'.includes(e.key) ? nodes.find(n => n.getBoundingClientRect().top > 90) : nodes.reverse().find(n => n.getBoundingClientRect().top < 55)
        next?.scrollIntoView({block: 'start'})
    })
}

async function postJson(url, body) {
    const res = await fetch(url, {method: 'POST', headers: {'X-Prism': '1', 'Content-Type': 'application/json'}, body: JSON.stringify(body)})
    return res.ok && res.json()
}

function jumpFile(index) {
    if (index === '') {
        return
    }
    const file = $('diff').children[Number(index)]
    file.open = true
    file.scrollIntoView({block: 'start'})
    $('files').value = index
    $('tree').querySelector('[aria-current]')?.removeAttribute('aria-current')
    $('tree').querySelector('button[data-index="' + index + '"]')?.setAttribute('aria-current', 'true')
}

function drawTree() {
    const tree = $('tree')
    tree.replaceChildren()
    const query = $('treeSearch').value.trim().toLowerCase()
    const root = {dirs: new Map(), files: []}
    let count = 0
    for (const option of $('files').options) {
        if (!option.value || !option.text.toLowerCase().includes(query)) {
            continue
        }
        const parts = option.text.split('/')
        const name = parts.pop()
        let node = root
        for (const part of parts) {
            if (!node.dirs.has(part)) {
                node.dirs.set(part, {dirs: new Map(), files: []})
            }
            node = node.dirs.get(part)
        }
        node.files.push({name, option})
        count++
    }

    function append(parent, node) {
        for (let [label, child] of node.dirs) {
            while (!child.files.length && child.dirs.size === 1) {
                const [next, sub] = child.dirs.entries().next().value
                label += '/' + next
                child = sub
            }
            const folder = document.createElement('details')
            folder.open = true
            const title = document.createElement('summary')
            title.title = label
            title.append(line('span', label))
            const group = document.createElement('div')
            append(group, child)
            folder.append(title, group)
            parent.append(folder)
        }
        for (const {name, option} of node.files) {
            const button = document.createElement('button')
            button.title = option.text
            button.dataset.index = option.value
            if (option.selected) {
                button.setAttribute('aria-current', 'true')
            }
            button.append(line('span', name))
            button.onclick = () => jumpFile(option.value)
            parent.append(button)
        }
    }

    append(tree, root)
    $('treeCount').textContent = count
    $('foldTree').hidden = !root.dirs.size
    $('foldTree').textContent = '全部折叠'
    if (!count) {
        tree.append(line('p', query ? '没有匹配的文件' : '暂无文件变更'))
    }
}
