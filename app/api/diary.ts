import { handleDiary } from '../server/handlers';
export function POST(req: Request) {
  return handleDiary(req);
}
