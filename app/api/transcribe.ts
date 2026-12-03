import { handleTranscribe } from '../server/handlers';
export function POST(req: Request) {
  return handleTranscribe(req);
}
