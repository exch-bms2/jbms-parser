package bms.model;

import java.util.*;
import java.util.Map.Entry;

import bms.model.Layer.EventType;
import bms.model.TimeLineTreeMap.TimeLineEntry;

import static bms.model.DecodeLog.State.*;

/**
 * 小節
 * 
 * @author exch
 */
public class Section {

	public static final int ILLEGAL = -1;
	public static final int LANE_AUTOPLAY = 1;
	public static final int SECTION_RATE = 2;
	public static final int BPM_CHANGE = 3;
	public static final int BGA_PLAY = 4;
	public static final int POOR_PLAY = 6;
	public static final int LAYER_PLAY = 7;
	public static final int BPM_CHANGE_EXTEND = 8;
	public static final int STOP = 9;

	public static final int P1_KEY_BASE = 1 * 36 + 1;
	public static final int P2_KEY_BASE = 2 * 36 + 1;
	public static final int P1_INVISIBLE_KEY_BASE = 3 * 36 + 1;
	public static final int P2_INVISIBLE_KEY_BASE = 4 * 36 + 1;
	public static final int P1_LONG_KEY_BASE = 5 * 36 + 1;
	public static final int P2_LONG_KEY_BASE = 6 * 36 + 1;
	public static final int P1_MINE_KEY_BASE = 13 * 36 + 1;
	public static final int P2_MINE_KEY_BASE = 14 * 36 + 1;

	public static final int SCROLL = 1020;
	public static final int SPEED = 1033;

	public static final int[] NOTE_CHANNELS = {P1_KEY_BASE, P2_KEY_BASE ,P1_INVISIBLE_KEY_BASE, P2_INVISIBLE_KEY_BASE, 
			P1_LONG_KEY_BASE, P2_LONG_KEY_BASE, P1_MINE_KEY_BASE, P2_MINE_KEY_BASE};

	/**
	 * 小節の拡大倍率
	 */
	private double rate = 1.0;
	/**
	 * POORアニメーション
	 */
	private int[] poor = new int[0];

	private final BMSModel model;

	private final double sectionnum;

	private final List<DecodeLog> log;
	
	private List<String> channellines;

	public Section(BMSModel model, Section prev, List<String> lines, IntDoubleTreeMap bpmtable,
			IntDoubleTreeMap stoptable, IntDoubleTreeMap scrolltable, IntDoubleTreeMap speedtable, List<DecodeLog> log) {
		this.model = model;
		this.log = log;
		final int base = model.getBase();
		
		channellines = new ArrayList<String>(lines.size());
		if (prev != null) {
			sectionnum = prev.sectionnum + prev.rate;
		} else {
			sectionnum = 0;
		}
		for (String line : lines) {
			int channel = ChartDecoder.parseInt36(line.charAt(4), line.charAt(5));
			switch (channel) {
			case ILLEGAL:
				log.add(new DecodeLog(WARNING, "チャンネル定義が無効です : " + line));
				break;
			// BGレーン
			case LANE_AUTOPLAY:
				// BGAレーン
			case BGA_PLAY:
			// レイヤー
			case LAYER_PLAY:
				channellines.add(line);
				break;
			// 小節の拡大率
			case SECTION_RATE:
				int colon_index = line.indexOf(":");
				try {
					double parsedRate = Double.parseDouble(line.substring(colon_index + 1));
					double nextSection = sectionnum + parsedRate;
					if (Double.isFinite(parsedRate) && parsedRate > 0
							&& Double.isFinite(nextSection) && nextSection > sectionnum) {
						rate = parsedRate;
					} else {
						log.add(new DecodeLog(WARNING, "小節の拡大率が不正です : " + line));
					}
				} catch (NumberFormatException e) {
					log.add(new DecodeLog(WARNING, "小節の拡大率が不正です : " + line));
				}
				break;
			// BPM変化
			case BPM_CHANGE:
				this.processData(line, (pos, data) -> {
					if(base == 62) {
						data = ChartDecoder.parseInt36(ChartDecoder.toBase62(data), 0); //間違った数値を再計算、62進数文字に戻して36進数数値化。
					}
					bpmchange.put(pos, (double) (data / 36) * 16 + (data % 36));
				});
				break;
			// POORアニメーション
			case POOR_PLAY:
				poor = this.splitData(line);
				// アニメーションが単一画像のみの定義の場合、0を除外する(ミスレイヤーチャンネルの定義が曖昧)
				int singleid = 0;
				for(int id : poor) {
					if(id != 0) {
						if(singleid != 0 && singleid != id) {
							singleid = -1;
							break;
						} else {
							singleid = id;
						}
					}
				}
				if(singleid != -1) {
					poor = new int[] {singleid};
				}
				break;
			// BPM変化(拡張)
			case BPM_CHANGE_EXTEND:
				this.processData(line, (pos, data) -> {
					int bpmIndex = bpmtable.indexOf(data);
					if (bpmIndex >= 0) {
						bpmchange.put(pos, bpmtable.valueAt(bpmIndex));
					} else {
						log.add(new DecodeLog(WARNING, "未定義のBPM変化を参照しています : " + toId(data, base)));
					}
				});
				break;
			// ストップシーケンス
			case STOP:
				this.processData(line, (pos, data) -> {
					final int stopIndex = stoptable.indexOf(data);
					if (stopIndex >= 0) {
						stop.put(pos, stoptable.valueAt(stopIndex));
					} else {
						log.add(new DecodeLog(WARNING, "未定義のSTOPを参照しています : " + toId(data, base)));
					}
				});
				break;
				// scroll
			case SCROLL:
				this.processData(line, (pos, data) -> {
					final int scrollIndex = scrolltable.indexOf(data);
					if (scrollIndex >= 0) {
						scroll.put(pos, scrolltable.valueAt(scrollIndex));
					} else {
						log.add(new DecodeLog(WARNING, "未定義のSCROLLを参照しています : " + toId(data, base)));
					}
				});
				break;
			case SPEED:
				this.processData(line, (pos, data) -> {
					final int speedIndex = speedtable.indexOf(data);
					if (speedIndex >= 0) {
						speed.put(pos, speedtable.valueAt(speedIndex));
					} else {
						log.add(new DecodeLog(WARNING, "未定義のSPEEDを参照しています : " + toId(data, base)));
					}
				});
				break;
			}
			
			int basech = 0;
			int ch2 = -1;
			for(int ch : NOTE_CHANNELS) {
				if (ch <= channel && channel <= ch + 8) {
					basech = ch;
					ch2 = channel - ch;					
					channellines.add(line);
					break;
				}				
			}
			// 5/10KEY -> 7/14KEY
			if(ch2 == 7 || ch2 == 8) {
				final Mode mode = (model.getMode() == Mode.BEAT_5K) ? Mode.BEAT_7K : (model.getMode() == Mode.BEAT_10K ? Mode.BEAT_14K : null);
				if(mode != null && hasData(line)) {
					model.setMode(mode);
				}
			}
			// 5/7KEY -> 10/14KEY			
			if(basech == P2_KEY_BASE || basech == P2_INVISIBLE_KEY_BASE || basech == P2_LONG_KEY_BASE || basech ==P2_MINE_KEY_BASE) {
				final Mode mode = (model.getMode() == Mode.BEAT_5K) ? Mode.BEAT_10K : (model.getMode() == Mode.BEAT_7K ? Mode.BEAT_14K : null);
				if(mode != null && hasData(line)) {
					model.setMode(mode);
				}
			}			
		}
	}
	
	private int[] splitData(String line) {
		final int base = model.getBase();
		final int findex = line.indexOf(":") + 1;
		final int lindex = line.length();
		final int split = (lindex - findex) / 2;
		int[] result = new int[split];
		boolean invalid = false;
		for (int i = 0; i < split; i++) {
			if (base == 62) {
				result[i] = ChartDecoder.parseInt62(line.charAt(findex + i * 2), line.charAt(findex + i * 2 + 1));
			} else {
				result[i] = ChartDecoder.parseInt36(line.charAt(findex + i * 2), line.charAt(findex + i * 2 + 1));
			}
			if(result[i] == -1) {
				invalid = true;
				result[i] = 0;
			}
		}
		if(invalid) {
			logInvalidData(line);
		}
		return result;			
	}
	
	private void processData(String line, DataProcessor processor) {
		final int base = model.getBase();
		final int findex = line.indexOf(":") + 1;
		final int lindex = line.length();
		final int split = (lindex - findex) / 2;
		int result;
		boolean invalid = false;
		for (int i = 0; i < split; i++) {
			if (base == 62) {
				result = ChartDecoder.parseInt62(line.charAt(findex + i * 2), line.charAt(findex + i * 2 + 1));
			} else {
				result = ChartDecoder.parseInt36(line.charAt(findex + i * 2), line.charAt(findex + i * 2 + 1));
			}
			if(result > 0) {
				processor.process((double)i / split, result);
			} else if(result == -1){
				invalid = true;
			}
		}
		if(invalid) {
			logInvalidData(line);
		}
	}

	private void logInvalidData(String line) {
		log.add(new DecodeLog(WARNING, model.getTitle() + ":チャンネル定義中の不正な値:" + line));
	}

	/**
	 * チャンネル定義に0以外の有効な値が含まれるかどうかを返す。不正な値は無視し、ログも出さない
	 */
	private boolean hasData(String line) {
		final int base = model.getBase();
		final int lindex = line.length();
		for (int i = line.indexOf(":") + 1; i + 1 < lindex; i += 2) {
			final char c1 = line.charAt(i);
			final char c2 = line.charAt(i + 1);
			if ((base == 62 ? ChartDecoder.parseInt62(c1, c2) : ChartDecoder.parseInt36(c1, c2)) > 0) {
				return true;
			}
		}
		return false;
	}

	/**
	 * 定義番号を譜面上の2桁の表記に変換する
	 */
	static String toId(int data, int base) {
		if (base == 62) {
			return ChartDecoder.toBase62(data);
		}
		final String id = Integer.toString(data, 36).toUpperCase(Locale.ROOT);
		return id.length() < 2 ? "0" + id : id;
	}

	private static void checkWav(int[] wavmap, int data, BitSet undefinedWavs) {
		if (wavmap[data] == -2) {
			undefinedWavs.set(data);
		}
	}

	private static String noteName(Note note) {
		return note instanceof MineNote ? "地雷ノート" : note instanceof LongNote ? "ロングノート" : "通常ノート";
	}
	
	interface DataProcessor {
		public void process(double pos, int data);
	}

	private final TreeMap<Double, Double> bpmchange = new TreeMap<Double, Double>();
	private final TreeMap<Double, Double> stop = new TreeMap<Double, Double>();
	private final TreeMap<Double, Double> scroll = new TreeMap<Double, Double>();
	private final TreeMap<Double, Double> speed = new TreeMap<Double, Double>();

	private static final int[] CHANNELASSIGN_BEAT5 = { 0, 1, 2, 3, 4, 5, -1, -1, -1, 6, 7, 8, 9, 10, 11, -1, -1, -1 };
	private static final int[] CHANNELASSIGN_BEAT7 = { 0, 1, 2, 3, 4, 7, -1, 5, 6, 8, 9, 10, 11, 12, 15, -1, 13, 14 };
	private static final int[] CHANNELASSIGN_POPN = { 0, 1, 2, 3, 4, -1,-1,-1,-1,-1, 5, 6, 7, 8,-1,-1,-1,-1 };

	private TimeLineTreeMap tlcache;

	/**
	 * SectionモデルからTimeLineモデルを作成し、BMSModelに登録する
	 *
	 * @param undefinedWavs
	 *            ノートから参照されている未定義の#WAVの番号を追加する
	 */
	public void makeTimeLines(int[] wavmap, int[] bgamap, TimeLineTreeMap tlcache, List<LongNote>[] lnlist, LongNote[] startln, TimeLine[] lastNoteTimeLine, BitSet undefinedWavs) {
		final int lnobj = model.getLnobj();
		final int lnmode = model.getLnmode();
		this.tlcache = tlcache;
		final int[] cassign = model.getMode() == Mode.POPN_9K ? CHANNELASSIGN_POPN : 
			(model.getMode() == Mode.BEAT_7K || model.getMode() == Mode.BEAT_14K ? CHANNELASSIGN_BEAT7 : CHANNELASSIGN_BEAT5);
		final int base = model.getBase();
		// 小節線追加
		final TimeLine basetl = getTimeLine(sectionnum);
		basetl.setSectionLine(true);
		
		if(poor.length > 0) {
			final Layer.Sequence[] poors = new Layer.Sequence[poor.length + 1];
			final int poortime = 500;
			
			for (int i = 0; i < poor.length; i++) {
				if (bgamap[poor[i]] != -2) {
					poors[i] = new Layer.Sequence((long)(i * poortime / poor.length), bgamap[poor[i]]);
				} else {
					poors[i] = new Layer.Sequence((long)(i * poortime / poor.length), -1);
				}
			}
			poors[poors.length - 1] = new Layer.Sequence(poortime);
			basetl.setEventlayer(new Layer[] {new Layer(new Layer.Event(EventType.MISS, 1),new Layer.Sequence[][] {poors})});			
		}
		// BPM変化。ストップシーケンステーブル準備
		Iterator<Entry<Double, Double>> stops = stop.entrySet().iterator();			
		Map.Entry<Double, Double> ste = stops.hasNext() ? stops.next() : null;
		Iterator<Entry<Double, Double>> bpms = bpmchange.entrySet().iterator();			
		Map.Entry<Double, Double> bce = bpms.hasNext() ? bpms.next() : null;
		Iterator<Entry<Double, Double>> scrolls = scroll.entrySet().iterator();			
		Map.Entry<Double, Double> sce = scrolls.hasNext() ? scrolls.next() : null;
		Iterator<Entry<Double, Double>> speeds = speed.entrySet().iterator();
		Map.Entry<Double, Double> spe = speeds.hasNext() ? speeds.next() : null;

		while(ste != null || bce != null || sce != null || spe != null) {
			final double bc = bce != null ? bce.getKey() : 2;
			final double st = ste != null ? ste.getKey() : 2;
			final double sc = sce != null ? sce.getKey() : 2;
			final double sp = spe != null ? spe.getKey() : 2;
			if(sp <= sc && sp <= st && sp <= bc) {
				getTimeLine(sectionnum + sp * rate).setSpeedObj(spe.getValue());
				spe = speeds.hasNext() ? speeds.next() : null;
			} else if(sc <= st && sc <= bc) {
				getTimeLine(sectionnum + sc * rate).setScroll(sce.getValue());
				sce = scrolls.hasNext() ? scrolls.next() : null;
			} else if(bc <= st) {
				getTimeLine(sectionnum + bc * rate).setBPM(bce.getValue());
				bce = bpms.hasNext() ? bpms.next() : null;
			} else if(st <= 1){
				final TimeLine tl = getTimeLine(sectionnum + ste.getKey() * rate);
				tl.setStop((long) (1000.0 * 1000 * 60 * 4 * ste.getValue() / (tl.getBPM())));
				ste = stops.hasNext() ? stops.next() : null;
			}
		}
		
		for(String line : channellines) {
			int channel = ChartDecoder.parseInt36(line.charAt(4), line.charAt(5));
			int tmpkey = 0;
			if(channel >= P1_KEY_BASE && channel < P1_KEY_BASE + 9) {
				tmpkey = cassign[channel - P1_KEY_BASE];
				channel = P1_KEY_BASE;
			} else if(channel >= P2_KEY_BASE && channel < P2_KEY_BASE + 9) {
				tmpkey = cassign[channel - P2_KEY_BASE + 9];
				channel = P1_KEY_BASE;
			} else if(channel >= P1_INVISIBLE_KEY_BASE && channel < P1_INVISIBLE_KEY_BASE + 9) {
				tmpkey = cassign[channel - P1_INVISIBLE_KEY_BASE];
				channel = P1_INVISIBLE_KEY_BASE;
			} else if(channel >= P2_INVISIBLE_KEY_BASE && channel < P2_INVISIBLE_KEY_BASE + 9) {
				tmpkey = cassign[channel - P2_INVISIBLE_KEY_BASE + 9];
				channel = P1_INVISIBLE_KEY_BASE;
			} else if(channel >= P1_LONG_KEY_BASE && channel < P1_LONG_KEY_BASE + 9) {
				tmpkey = cassign[channel - P1_LONG_KEY_BASE];
				channel = P1_LONG_KEY_BASE;
			} else if(channel >= P2_LONG_KEY_BASE && channel < P2_LONG_KEY_BASE + 9) {
				tmpkey = cassign[channel - P2_LONG_KEY_BASE + 9];
				channel = P1_LONG_KEY_BASE;
			} else if(channel >= P1_MINE_KEY_BASE && channel < P1_MINE_KEY_BASE + 9) {
				tmpkey = cassign[channel - P1_MINE_KEY_BASE];
				channel = P1_MINE_KEY_BASE;
			} else if(channel >= P2_MINE_KEY_BASE && channel < P2_MINE_KEY_BASE + 9) {
				tmpkey = cassign[channel - P2_MINE_KEY_BASE + 9];
				channel = P1_MINE_KEY_BASE;
			}
			final int key = tmpkey;
			if(key == -1) {
				// 使用しないレーンでも不正な値は報告する
				this.processData(line, (pos, data) -> {});
				continue;
			}
			switch (channel) {
			case P1_KEY_BASE:
				this.processData(line, (pos, data) -> {
					// normal note, lnobj
					final TimeLine tl = getTimeLine(sectionnum + rate * pos);
					if (tl.existNote(key)) {
						log.add(new DecodeLog(WARNING, "通常ノート追加時に衝突が発生しました : " + (key + 1) + ":"
								+ tl.getTime()));
					}
					if (data == lnobj) {
						// LN終端処理
						final TimeLine tl2 = lastNoteTimeLine[key];
						if (tl2 != null && tl2.getSection() < tl.getSection() && tl2.existNote(key)) {
							final Note note = tl2.getNote(key);
							if (note instanceof NormalNote) {
								// LNOBJの直前のノートをLNに差し替える
								LongNote ln = new LongNote(note.getWav());
								ln.setType(lnmode);
								tl2.setNote(key, ln);
								LongNote lnend = new LongNote(-2);
								tl.setNote(key, lnend);
								ln.setPair(lnend);
								
								if (lnlist[key] == null) {
									lnlist[key] = new ArrayList<LongNote>();
								}
								lnlist[key].add(ln);
								lastNoteTimeLine[key] = tl;
							} else if (note instanceof LongNote && ((LongNote) note).getPair() == null) {
								log.add(new DecodeLog(WARNING,
										"LNレーンで開始定義し、LNオブジェクトで終端定義しています。レーン: " + (key + 1) + " - Section : "
												+ tl2.getSection()  + " - " + tl.getSection()));
								LongNote lnend = new LongNote(-2);
								tl.setNote(key, lnend);
								((LongNote) note).setPair(lnend);
								
								if (lnlist[key] == null) {
									lnlist[key] = new ArrayList<LongNote>();
								}
								lnlist[key].add((LongNote) note);
								startln[key] = null;
								lastNoteTimeLine[key] = tl;
							} else {
								log.add(new DecodeLog(WARNING, "LNオブジェクトの対応が取れません。レーン: " + (key + 1)
										+ " - Time(ms):" + tl2.getTime()));
							}
						} else {
							log.add(new DecodeLog(WARNING, "LNオブジェクトに対応する始点のノートがありません。レーン: " + (key + 1)
									+ " - Time(ms):" + tl.getTime()));
						}
					} else {
						checkWav(wavmap, data, undefinedWavs);
						tl.setNote(key, new NormalNote(wavmap[data]));
						lastNoteTimeLine[key] = tl;
					}							
				});
				break;				
			case P1_INVISIBLE_KEY_BASE:
				this.processData(line, (pos, data) -> {
					checkWav(wavmap, data, undefinedWavs);
					getTimeLine(sectionnum + rate * pos).setHiddenNote(key, new NormalNote(wavmap[data]));
				});
				break;				
			case P1_LONG_KEY_BASE:
				this.processData(line, (pos, data) -> {
					// long note
					final TimeLine tl = getTimeLine(sectionnum + rate * pos);
					final boolean insideln = isInsideLongNote(lnlist[key], tl.getSection());

					if(!insideln) {
						// LN処理
						if (startln[key] == null) {
							if(tl.existNote(key)) {
								Note note = tl.getNote(key);
								log.add(new DecodeLog(WARNING, "LN開始位置に" + noteName(note) + "が存在します。レーン: "
										+ (key + 1) + " - Time(ms):" + tl.getTime()));
								if(note instanceof NormalNote && note.getWav() != wavmap[data]) {
									tl.addBackGroundNote(note);
								}								
						}
						checkWav(wavmap, data, undefinedWavs);
						LongNote ln = new LongNote(wavmap[data]);
						tl.setNote(key, ln);
						startln[key] = ln;
						lastNoteTimeLine[key] = tl;
					} else if(startln[key].getSection() == Double.MIN_VALUE){
						startln[key] = null;
					} else {
						// LN終端処理
						for (int i = tlcache.lowerIndex(tl.getSection()); i >= 0 && tlcache.keyAt(i) > startln[key].getSection(); i--) {
							final TimeLine tl2 = tlcache.valueAt(i).timeline;
							if(tl2.existNote(key)){
								Note note = tl2.getNote(key);
								log.add(new DecodeLog(WARNING, "LN内に" + noteName(note) + "が存在します。レーン: "
										+ (key + 1) + " - Time(ms):" + tl2.getTime()));
								tl2.setNote(key, null);
								if(lastNoteTimeLine[key] == tl2) {
									lastNoteTimeLine[key] = null;
								}
								if(note instanceof NormalNote) {
									tl2.addBackGroundNote(note);
								}
							}										
						}
						Note note = startln[key];
						((LongNote)note).setType(lnmode);
						LongNote noteend = new LongNote(startln[key].getWav() != wavmap[data] ? wavmap[data] : -2);
						tl.setNote(key, noteend);
						((LongNote)note).setPair(noteend);
						if (lnlist[key] == null) {
							lnlist[key] = new ArrayList<LongNote>();
						}
						lnlist[key].add((LongNote) note);											
						
						startln[key] = null;
						lastNoteTimeLine[key] = tl;
					}								
				} else {
					if (startln[key] == null) {
							LongNote ln = new LongNote(wavmap[data]);
							ln.setSection(Double.MIN_VALUE);
							startln[key] = ln;
							log.add(new DecodeLog(WARNING, "LN内にLN開始ノートを定義しようとしています : "
									+ (key + 1) + " - Section : " + tl.getSection() + " - Time(ms):" + tl.getTime()));
					} else {
						if(startln[key].getSection() != Double.MIN_VALUE) {
							final TimeLine starttl = tlcache.get(startln[key].getSection()).timeline;
							starttl.setNote(key,  null);
							if(lastNoteTimeLine[key] == starttl) {
								lastNoteTimeLine[key] = null;
							}
						}
						startln[key] = null;										
						log.add(new DecodeLog(WARNING, "LN内にLN終端ノートを定義しようとしています : "
									+ (key + 1) + " - Section : " + tl.getSection() + " - Time(ms):" + tl.getTime()));
						}
					}
				});
				break;				
			case P1_MINE_KEY_BASE:
				// mine note
				this.processData(line, (pos, data) -> {
					final TimeLine tl = getTimeLine(sectionnum + rate * pos);
					final boolean insideln = tl.existNote(key) || isInsideLongNote(lnlist[key], tl.getSection());

					if(!insideln) {
						if(base == 62) {
							data = ChartDecoder.parseInt36(ChartDecoder.toBase62(data), 0); //間違った数値を再計算、62進数文字に戻して36進数数値化。
						}
						tl.setNote(key, new MineNote(wavmap[0], data));								
						lastNoteTimeLine[key] = tl;
					} else {
						log.add(new DecodeLog(WARNING, "地雷ノート追加時に衝突が発生しました : " + (key + 1) + ":"
								+ tl.getTime()));								
					}
				});
				break;
			case LANE_AUTOPLAY:
				// BGレーン
				this.processData(line, (pos, data) -> {
					checkWav(wavmap, data, undefinedWavs);
					getTimeLine(sectionnum + rate * pos).addBackGroundNote(new NormalNote(wavmap[data]));
				});
				break;
			case BGA_PLAY:
				this.processData(line, (pos, data) -> {
					getTimeLine(sectionnum + rate * pos).setBGA(bgamap[data]);
				});
				break;
			case LAYER_PLAY:
				this.processData(line, (pos, data) -> {
					getTimeLine(sectionnum + rate * pos).setLayer(bgamap[data]);
				});
				break;

			}
		}
	}
	
	/**
	 * 指定位置が既に確定したLNの範囲内(始点、終点を含む)かどうかを返す。
	 * LNは終端が処理された小節の順にリストへ追加されるため、終端がこの小節より前のLNが
	 * 見つかった時点で、それ以前のLNは全てこの小節より前に終わっている。
	 */
	private boolean isInsideLongNote(List<LongNote> lns, double section) {
		if (lns == null) {
			return false;
		}
		for (int i = lns.size() - 1; i >= 0; i--) {
			final LongNote ln = lns.get(i);
			final double end = ln.getPair().getSection();
			if (end < sectionnum) {
				return false;
			}
			if (ln.getSection() <= section && section <= end) {
				return true;
			}
		}
		return false;
	}

	private TimeLine getTimeLine(double section) {
		final TimeLineEntry tlc = tlcache.get(section);
		if (tlc != null) {
			return tlc.timeline;
		}
		
		int lowerIndex = tlcache.lowerIndex(section);
		double lowerSection = tlcache.keyAt(lowerIndex);
		TimeLineEntry lower = tlcache.valueAt(lowerIndex);
		double scroll = lower.timeline.getScroll();
		double bpm = lower.timeline.getBPM();
        double speed = lower.timeline.getSpeed();
		double time = lower.time + lower.timeline.getMicroStop() + (240000.0 * 1000 * (section  - lowerSection)) / bpm;
		
		TimeLine tl = new TimeLine(section, (long)time, model.getMode().key);
		tl.setBPM(bpm);
		tl.setScroll(scroll);
        tl.setSpeed(speed);
		tlcache.put(section, time, tl);
		return tl;
	}
}
