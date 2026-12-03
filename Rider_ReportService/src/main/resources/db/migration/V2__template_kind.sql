-- HTML report templates: a template is now either STYLE (styles for the code-built PDF/Excel) or HTML (an
-- administrator-written HTML + CSS page rendered to PDF). The HTML body and its metadata live in the existing jsonb
-- payload; the kind is also a column so the per-product default-template lookups can leave HTML templates out.
-- Every existing row becomes STYLE through the column default (no data is rewritten).
ALTER TABLE template_config ADD COLUMN template_kind VARCHAR(16) NOT NULL DEFAULT 'STYLE';
CREATE INDEX idx_template_config_tenant_product_format_kind
    ON template_config (owner_tenant_id, product_name, report_format, template_kind);
