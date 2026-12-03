import { handlePickPhoto } from '../server/handlers';
export function POST(req: Request) {
  return handlePickPhoto(req);
}
