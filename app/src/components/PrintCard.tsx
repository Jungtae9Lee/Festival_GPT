import { CARD_TYPE, FAMILY, AI_NOTE } from '../lib/fonts';
import { focusPosition } from '../lib/layout';
import { stampText } from '../lib/date';
import { blobUrl } from '../lib/image';
import type { Entry, Photo } from '../lib/types';

interface Props {
  entry: Pick<Entry, 'date' | 'diary' | 'font' | 'layout'>;
  photo?: Photo;
  developing?: boolean;
  onClick?: () => void;
  label?: string;
}

/** 일기 카드. 안쪽 색은 라이트/다크와 무관하게 고정이고, 크기는 카드 폭 비율(cqw)로 잡아 이미지 내보내기와 맞춘다. */
export function PrintCard({ entry, photo, developing, onClick, label }: Props) {
  const kind = photo ? entry.layout.kind : 'blank';
  const t = CARD_TYPE[kind][entry.font];
  const textStyle = {
    fontFamily: FAMILY[entry.font],
    fontSize: `${t.size}cqw`,
    lineHeight: t.lh,
    fontWeight: t.weight,
  };
  const s = entry.layout.scrim || 0.58;
  const top = entry.layout.textPos === 'top';
  const scrim = `linear-gradient(${top ? 'to bottom' : 'to top'}, rgba(0,0,0,${s}) 0%, rgba(0,0,0,${(s * 0.48).toFixed(3)}) 28%, rgba(0,0,0,0) 46%)`;
  const Tag = onClick ? 'button' : 'div';

  return (
    <div className="card-box">
      <Tag
        className={`print ${kind}${developing ? ' developing' : ''}`}
        onClick={onClick}
        aria-label={label ?? `${entry.date} 일기 카드: ${entry.diary.overlay}`}
        style={onClick ? { width: '100%', border: 0, cursor: 'pointer' } : undefined}
      >
        {kind === 'blank' ? (
          <div className="paperbody">
            <span className="stampd">{stampText(entry.date)}</span>
            <div className="txt" style={textStyle}>
              {entry.diary.overlay}
            </div>
          </div>
        ) : (
          <>
            <div className="photo">
              {photo && <img src={blobUrl(photo.blob)} alt="" style={{ objectPosition: focusPosition(photo.aiFocus ?? photo.stats.focus) }} />}
              {kind === 'overlay' && (
                <>
                  <div className="scrim" style={{ background: scrim }} />
                  <div className={`over${top ? ' top' : ''}`} style={textStyle}>
                    {entry.diary.overlay}
                  </div>
                </>
              )}
              <span className="stampd">{stampText(entry.date)}</span>
            </div>
            {kind === 'margin' && (
              <div className="memo" style={textStyle}>
                <span>{entry.diary.overlay}</span>
              </div>
            )}
          </>
        )}
        <div className="foot">{AI_NOTE}</div>
      </Tag>
    </div>
  );
}

/** 현상 대기 중인 빈 인화지 */
export function WaitingCard() {
  return (
    <div className="card-box">
      <div className="print waiting" aria-hidden="true">
        <div className="photo" />
        <div className="foot">.</div>
      </div>
    </div>
  );
}
