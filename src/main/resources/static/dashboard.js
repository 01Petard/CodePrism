/*
[INPUT]: 工作台分页接口、app.js 的请求与项目操作。
[OUTPUT]: 项目、项目内评审和待处理问题的独立搜索与翻页。
[POS]: 仅在工作台首页加载列表。
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
async function dashboard() {
    const stats = {projects: project.options.length - 1, ...await request('/overview/stats')}
    const labels = {projects: '接入项目', reviews: '累计评审', today: '今日评审', pending: '待处理问题', high: '高风险问题', tokens: '累计 Tokens'}
    for (const [key, label] of Object.entries(labels)) {
        const tile = line('div', '', 'metric ' + key)
        tile.append(line('small', label), line('b', Number(stats[key]).toLocaleString()))
        $('metrics').append(tile)
    }
    const date = value => new Date(value).toLocaleString('zh-CN', {month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit'})

    function link(url, title, meta) {
        const a = line('a', '', 'entry')
        a.href = url
        const text = line('div', '')
        text.append(line('b', title), line('small', meta))
        a.append(text)
        return a
    }

    function pagedList(host, search, endpoint, renderItem, empty, size) {
        let pageSize = size
        let sequence = 0
        let timer
        const rows = line('div', '')
        const pager = line('div', '', 'listPager')
        const total = line('small', '')
        total.setAttribute('aria-live', 'polite')
        const sizes = document.createElement('select')
        sizes.setAttribute('aria-label', '每页条数')
        for (const n of [5, 10, 20, 50]) {
            sizes.add(new Option(n + ' 条 / 页', n))
        }
        sizes.value = size
        stylePicker(sizes)
        const prev = line('button', '上一页')
        const current = line('span', '')
        const next = line('button', '下一页')
        pager.append(total, sizes, prev, current, next)
        host.append(rows, pager)

        async function loadPage(pageIndex) {
            clearTimeout(timer)
            const token = ++sequence
            const keyword = search.value.trim()
            const params = new URLSearchParams({keyword, pageIndex, pageSize})
            rows.setAttribute('aria-busy', 'true')
            prev.disabled = next.disabled = true
            try {
                const data = await request(endpoint + '?' + params)
                if (token !== sequence) {
                    return
                }
                const pages = Math.max(1, Math.ceil(data.total / pageSize))
                if (pageIndex > pages) {
                    return loadPage(pages)
                }
                rows.replaceChildren(...data.records.map(renderItem))
                if (!data.records.length) {
                    rows.append(line('p', keyword ? '没有匹配的结果' : empty))
                }
                total.textContent = '共 ' + data.total + ' 条'
                current.textContent = pageIndex + ' / ' + pages
                prev.disabled = pageIndex === 1
                next.disabled = pageIndex === pages
                prev.onclick = () => loadPage(pageIndex - 1)
                next.onclick = () => loadPage(pageIndex + 1)
                pager.hidden = data.total === 0
            } catch (error) {
                if (token === sequence) {
                    const retry = line('button', '重新加载')
                    retry.onclick = () => loadPage(pageIndex)
                    rows.replaceChildren(line('p', error.message), retry)
                    pager.hidden = true
                }
            } finally {
                if (token === sequence) {
                    rows.removeAttribute('aria-busy')
                }
            }
        }
        sizes.onchange = () => {
            pageSize = Number(sizes.value)
            loadPage(1)
        }
        search.oninput = () => {
            sequence++
            clearTimeout(timer)
            timer = setTimeout(() => loadPage(1), 250)
        }
        search.onkeydown = e => {
            if (e.key === 'Enter' && !e.isComposing) {
                loadPage(1)
            }
        }
        loadPage(1)
    }

    function reviewRow(r) {
        const a = link('/?project=' + r.project_id + '&task=' + r.id,
            '#' + r.id + ' · ' + r.revision.slice(0, 8), r.model + ' · ' + date(r.created_at))
        a.append(line('span', states[r.status] + (r.score == null ? '' : ' · ' + r.score + ' 分'), 'badge ' + r.status))
        return a
    }

    function projectRow(p) {
        const group = line('div', '', 'projectGroup')
        const row = line('div', '', 'projectRow')
        const a = link('/?project=' + p.id, p.name, p.last_review ? '最近评审 · ' + date(p.last_review) : '尚未评审')
        a.prepend(line('span', p.name.slice(0, 1).toUpperCase(), 'initial'))
        const del = line('button', '删除', 'deleteLink')
        del.setAttribute('aria-label', '删除项目 ' + p.name)
        del.onclick = () => removeProject(p.id, p.name)
        const toggle = line('button', '评审记录 · ' + p.reviews, 'historyToggle')
        const history = line('div', '', 'projectHistory')
        history.id = 'history-' + p.id
        history.hidden = true
        toggle.setAttribute('aria-controls', history.id)
        toggle.setAttribute('aria-expanded', 'false')
        toggle.onclick = () => {
            history.hidden = !history.hidden
            toggle.setAttribute('aria-expanded', String(!history.hidden))
            if (!history.childElementCount) {
                const bar = line('div', '', 'bar')
                const search = document.createElement('input')
                search.type = 'search'
                search.placeholder = '搜索评审编号、提交、模型或状态'
                search.setAttribute('aria-label', '搜索评审记录')
                bar.append(line('b', '评审记录'), search)
                history.append(bar)
                pagedList(history, search, '/overview/projects/' + p.id + '/reviews', reviewRow, '暂无评审记录', 5)
            }
        }
        row.append(a, toggle, del)
        group.append(row, history)
        return group
    }

    function issueRow(i) {
        const a = link('/?project=' + i.project_id + '&task=' + i.review_id + '&issue=' + i.id,
            i.title, [i.name, '#' + i.review_id, i.file].filter(Boolean).join(' · '))
        a.prepend(riskBadge(i.severity))
        return a
    }

    pagedList($('recent'), $('filterProjects'), '/overview/projects', projectRow, '导入 Git 仓库，开始首次评审。', 5)
    pagedList($('pendingIssues'), $('filterIssues'), '/overview/issues', issueRow, '暂无待处理问题', 10)
}
