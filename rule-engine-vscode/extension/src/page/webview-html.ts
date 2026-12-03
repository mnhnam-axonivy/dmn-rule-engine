import { randomBytes } from 'crypto';
import { env, Uri, type Webview } from 'vscode';

/** The page of the webview build in root, index.js and index.css, with a script only of this nonce. */
export const webviewHtml = (webview: Webview, root: Uri) => {
  const nonce = randomBytes(16).toString('base64');
  const script = webview.asWebviewUri(Uri.joinPath(root, 'index.js'));
  const style = webview.asWebviewUri(Uri.joinPath(root, 'index.css'));
  const source = webview.cspSource;
  return `<!doctype html>
<html lang="${env.language}">
  <head>
    <meta charset="UTF-8" />
    <meta
      http-equiv="Content-Security-Policy"
      content="default-src 'none'; style-src ${source} 'unsafe-inline'; font-src ${source} data:; img-src ${source} data:; script-src 'nonce-${nonce}';"
    />
    <meta name="viewport" content="width=device-width, initial-scale=1.0" />
    <link rel="stylesheet" href="${style}" />
  </head>
  <body>
    <div id="root"></div>
    <script type="module" nonce="${nonce}" src="${script}"></script>
  </body>
</html>`;
};
