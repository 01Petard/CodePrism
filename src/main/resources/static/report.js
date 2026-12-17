/*
[INPUT]: 本机 Markdown 预览接口、评审快照与统一差异。
[OUTPUT]: 整体结论、问题索引、风险卡片和文档变更预览。
[POS]: app.js 在报告与代码行中复用的展示逻辑。
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
const riskLabels = {CRITICAL: '严重', HIGH: '高风险', MEDIUM: '中风险', LOW: '低风险', INFO: '提示'}

async function markdownPreview(container, source) {
    container.classList.add('markdown')
    container.textContent = source
    if (!source.trim()) {
        return
    }
    try {
        const html = await request('/markdown', source)
        const template = document.createElement('template')
        template.innerHTML = html
        // 预览不加载外部资源，不继承模型给出的样式或事件。
        for (const el of template.content.querySelectorAll('*')) {
            if (!/^(H[1-6]|P|UL|OL|LI|STRONG|EM|CODE|PRE|BLOCKQUOTE|HR|BR|TABLE|THEAD|TBODY|TH|TR|TD|A)$/.test(el.tagName)) {
                el.replaceWith(el.textContent)
                continue
            }
            const href = el.getAttribute('href')
            for (const attr of [...el.attributes]) {
                el.removeAttribute(attr.name)
            }
            if (el.tagName === 'A' && /^https?:\/\//i.test(href)) {
                el.href = href
                el.target = '_blank'
                el.rel = 'noopener noreferrer'
            }
        }
        container.replaceChildren(template.content)
    } catch {
        container.prepend(line('small', 'Markdown 渲染失败，以下为原文'))
    }
}

function renderReport(data, comparison = false) {
    const block = line('div', '', 'report-block')
    const summary = line('div', '')
    block.append(summary)
    const split = data.report.lastIndexOf('\n## 覆盖范围\n')
    const overview = split < 0 ? data.report : data.report.slice(0, split)
    markdownPreview(summary, overview)
    if (data.issues.length) {
        block.append(line('h3', '评审问题 · ' + data.issues.length))
        for (const issue of data.issues) {
            if (comparison) {
                block.append(issueCard(issue))
                continue
            }
            const entry = line('button', '', 'issue-link')
            entry.append(riskBadge(issue.severity), line('span', issue.title))
            entry.onclick = () => {
                const card = $('issue-' + issue.id)
                const parent = card.closest('details')
                if (parent) {
                    parent.open = true
                }
                card.scrollIntoView({block: 'center'})
                card.querySelector('select').focus({preventScroll: true})
            }
            block.append(entry)
        }
    }
    if (data.coverage || data.skipped) {
        const details = document.createElement('details')
        details.open = data.status === 'PARTIAL'
        details.append(line('summary', '覆盖范围'), line('div', [data.coverage, data.skipped].filter(Boolean).join('\n')
            .replace(/diff --git a\/.*? b\//g, ''), 'coverage'))
        block.append(details)
    }
    return block
}

function riskBadge(severity) {
    return line('span', riskLabels[severity] || severity, 'risk ' + severity)
}

function issueCard(issue) {
    const card = line('div', '', 'issue ' + issue.severity)
    const header = line('div', '', 'issue-heading')
    header.append(riskBadge(issue.severity), line('b', issue.title))
    card.append(header)
    if (issue.file) {
        card.append(line('small', issue.file + (issue.line ? ' · L' + issue.line : '')))
    }
    for (const [label, text, style] of [['问题说明', issue.description, 'description'], ['修复建议', issue.suggestion, 'suggestion']]) {
        if (!text) {
            continue
        }
        const section = line('div', '', style)
        section.append(line('b', label))
        const p = line('p', '')
        text.split(/(`[^`\n]+`)/g).forEach((part, i) => p.append(i % 2 ? line('code', part.slice(1, -1)) : part))
        section.append(p)
        card.append(section)
    }
    return card
}

function addDocumentPreview(file, code) {
    const toggle = line('button', '预览变更后片段', 'preview-toggle')
    const preview = line('div', '', 'document-preview')
    preview.hidden = true
    file.append(toggle, preview)
    toggle.onclick = () => {
        preview.hidden = !preview.hidden
        toggle.textContent = preview.hidden ? '预览变更后片段' : '收起预览'
        if (!preview.hidden && !preview.childNodes.length) {
            const rows = [...code.querySelectorAll('.hunk, .diff-row:not(.minus)')]
            const source = rows.map(row => row.classList.contains('hunk') ? '\n\n---\n\n' : row.lastElementChild.textContent)
                .slice(1).join('\n')
            markdownPreview(preview, source.trim() ? source : '没有可预览的新版本文本')
        }
    }
}
