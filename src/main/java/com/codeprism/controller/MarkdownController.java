/*
[INPUT]: 报告或 Markdown 文件差异中的文本。
[OUTPUT]: 转义原始 HTML 的本地预览。
[POS]: 仅渲染文本，不访问仓库和外部资源。
[PROTOCOL]: Update this header on change, then check AGENTS.md
*/
package com.codeprism.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.commonmark.ext.gfm.tables.TablesExtension;
import org.commonmark.node.AbstractVisitor;
import org.commonmark.node.Image;
import org.commonmark.node.Text;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.html.HtmlRenderer;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@Tag(name = "Markdown 预览")
@Schema(description = "评审与文档预览控制器")
public class MarkdownController {
    private final Parser parser;
    private final HtmlRenderer renderer;

    MarkdownController() {
        var extensions = List.of(TablesExtension.create());
        parser = Parser.builder().extensions(extensions).build();
        renderer = HtmlRenderer.builder().extensions(extensions).escapeHtml(true).sanitizeUrls(true).build();
    }

    @Operation(summary = "渲染 Markdown 文本和表格")
    @PostMapping(value = "/markdown", consumes = MediaType.TEXT_PLAIN_VALUE, produces = MediaType.TEXT_HTML_VALUE)
    String render(@RequestBody String markdown) {
        var document = parser.parse(markdown);
        document.accept(new AbstractVisitor() {
            @Override
            public void visit(Image image) {
                image.insertBefore(new Text("[图片已省略]"));
                image.unlink();
            }
        });
        return renderer.render(document);
    }
}
