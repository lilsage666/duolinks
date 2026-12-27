//go:build windows && amd64

package main

import (
	"fmt"
	"github.com/jchv/go-webview2/pkg/edge"
)

// The reserved .invalid origin is served exclusively from process memory.
// No URL contains embedded code/assets, no listening socket, no file mapping,
// no remote navigation. The nonce-bearing CSP remains inside the document.
func navigateEmbeddedDocument0921(c *edge.Chromium, html string, failure func(string)) error {
	uri := uiOrigin + "/" + scriptNonce
	if err := c.LockdownLocalDocument(uri); err != nil {
		return err
	}
	content := []byte(html)
	served := false
	c.WebResourceRequestedCallback = func(req *edge.ICoreWebView2WebResourceRequest, args *edge.ICoreWebView2WebResourceRequestedEventArgs) {
		url, err := req.GetUri()
		if err == nil && url == "about:blank" {
			return
		}
		responseCode, reason, headers, body := 403, "Forbidden", "Content-Type: text/plain\r\nCache-Control: no-store", []byte(nil)
		if err == nil && url == uri {
			responseCode, reason, headers, body = 200, "OK", "Content-Type: text/html; charset=utf-8\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff", content
		}
		r, e := c.Environment().CreateWebResourceResponse(body, responseCode, reason, headers)
		if e == nil && r != nil {
			defer r.Release()
			e = args.PutResponse(r)
			if e == nil {
				if responseCode == 200 {
					served = true
				}
				return
			}
		}
		failure("local document response failed")
		_ = c.Hide()
	}
	if e := c.AddResourceFilterChecked("*", edge.COREWEBVIEW2_WEB_RESOURCE_CONTEXT_ALL); e != nil {
		return e
	}
	c.NavigationCompletedCallback = func(_ *edge.ICoreWebView2, args *edge.ICoreWebView2NavigationCompletedEventArgs) {
		if served && !args.IsSuccess() {
			failure("local document navigation failed")
			return
		}
		if served && args.IsSuccess() {
			lastState = ""
			webState()
		}
	}
	c.Resize()
	if err := c.NavigateChecked(uri); err != nil {
		return fmt.Errorf("local document navigation: %w", err)
	}
	return nil
}
