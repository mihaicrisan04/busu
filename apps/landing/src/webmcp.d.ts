// WebMCP declarative API (developer.chrome.com/docs/ai/webmcp/declarative-api)
declare namespace astroHTML.JSX {
  interface FormHTMLAttributes {
    toolname?: string;
    tooldescription?: string;
    toolautosubmit?: boolean;
  }
  interface InputHTMLAttributes {
    toolparamdescription?: string;
  }
}

// set when an AI agent submitted the form; respondWith hands it the tool's result
interface SubmitEvent {
  readonly agentInvoked?: boolean;
  respondWith?(result: Promise<unknown>): void;
}
