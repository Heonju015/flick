package main

// A tiny read-only SQLite reader: just enough to scan one table out of a
// launcher's database (Modrinth keeps its logged-in accounts in app.db).
// It parses the file format directly so the launcher needs no SQLite driver.
// It handles interior/leaf table b-trees and overflow pages; it does not
// touch the write-ahead log, so a row written since the last checkpoint may
// be missed. That only means an account fails to import, never a bad read.

import (
	"encoding/binary"
	"errors"
	"fmt"
	"os"
)

type sqliteDB struct {
	data     []byte
	pageSize int
	usable   int
}

func openSQLite(path string) (*sqliteDB, error) {
	data, err := os.ReadFile(path)
	if err != nil {
		return nil, err
	}
	if len(data) < 100 || string(data[:16]) != "SQLite format 3\x00" {
		return nil, errors.New("not a SQLite database")
	}
	ps := int(binary.BigEndian.Uint16(data[16:18]))
	if ps == 1 {
		ps = 65536
	}
	if ps < 512 || ps&(ps-1) != 0 {
		return nil, fmt.Errorf("bad page size %d", ps)
	}
	reserved := int(data[20])
	db := &sqliteDB{data: data, pageSize: ps, usable: ps - reserved}
	if db.usable < 480 {
		return nil, errors.New("page too small")
	}
	return db, nil
}

// page returns the raw bytes of page n (1-based) and the offset where its
// b-tree header begins (page 1 carries the 100-byte file header first).
func (db *sqliteDB) page(n int) ([]byte, int, error) {
	if n < 1 {
		return nil, 0, fmt.Errorf("bad page %d", n)
	}
	start := (n - 1) * db.pageSize
	if start+db.pageSize > len(db.data) {
		return nil, 0, fmt.Errorf("page %d out of range", n)
	}
	p := db.data[start : start+db.pageSize]
	hdr := 0
	if n == 1 {
		hdr = 100
	}
	return p, hdr, nil
}

// readTable returns every row of a table as a slice of columns, each column a
// string (TEXT/BLOB) or int64 (INTEGER). rootPage is from sqlite_master.
func (db *sqliteDB) readTable(rootPage int) ([][]any, error) {
	var rows [][]any
	seen := map[int]bool{}
	var walk func(n int) error
	walk = func(n int) error {
		if seen[n] { // guard against a corrupt cycle
			return nil
		}
		seen[n] = true
		p, hdr, err := db.page(n)
		if err != nil {
			return err
		}
		if hdr >= len(p) {
			return errors.New("short page")
		}
		typ := p[hdr]
		cells := int(binary.BigEndian.Uint16(p[hdr+3 : hdr+5]))
		switch typ {
		case 0x05: // interior table: recurse into children
			ptrBase := hdr + 12
			for i := 0; i < cells; i++ {
				off := db.cellPtr(p, ptrBase, i)
				if off+4 > len(p) {
					continue
				}
				child := int(binary.BigEndian.Uint32(p[off : off+4]))
				if err := walk(child); err != nil {
					return err
				}
			}
			right := int(binary.BigEndian.Uint32(p[hdr+8 : hdr+12]))
			return walk(right)
		case 0x0d: // leaf table: decode records
			ptrBase := hdr + 8
			for i := 0; i < cells; i++ {
				off := db.cellPtr(p, ptrBase, i)
				row, err := db.leafCell(p, off)
				if err != nil {
					continue // skip a bad cell rather than fail the scan
				}
				rows = append(rows, row)
			}
			return nil
		default:
			return fmt.Errorf("unexpected page type 0x%02x", typ)
		}
	}
	if err := walk(rootPage); err != nil {
		return nil, err
	}
	return rows, nil
}

func (db *sqliteDB) cellPtr(p []byte, base, i int) int {
	o := base + i*2
	if o+2 > len(p) {
		return len(p) // forces callers' bounds checks to skip
	}
	return int(binary.BigEndian.Uint16(p[o : o+2]))
}

// leafCell decodes one table-leaf cell into its column values, following the
// overflow chain when the record does not fit on the page.
func (db *sqliteDB) leafCell(p []byte, off int) ([]any, error) {
	if off < 0 || off >= len(p) {
		return nil, errors.New("cell offset out of range")
	}
	payloadLen, n := uvarint(p[off:])
	if n <= 0 {
		return nil, errors.New("bad payload varint")
	}
	off += n
	_, n = uvarint(p[off:]) // rowid, unused
	if n <= 0 {
		return nil, errors.New("bad rowid varint")
	}
	off += n

	P := int(payloadLen)
	payload, err := db.payload(p, off, P)
	if err != nil {
		return nil, err
	}
	return parseRecord(payload)
}

// payload assembles P bytes starting at off, reading overflow pages if needed.
func (db *sqliteDB) payload(p []byte, off, P int) ([]byte, error) {
	if P < 0 {
		return nil, errors.New("negative payload")
	}
	X := db.usable - 35 // max payload kept on a leaf page without overflow
	if P <= X {
		if off+P > len(p) {
			return nil, errors.New("payload past page end")
		}
		return p[off : off+P], nil
	}
	M := ((db.usable - 12) * 32 / 255) - 23
	K := M + (P-M)%(db.usable-4)
	local := M
	if K <= X {
		local = K
	}
	if off+local+4 > len(p) {
		return nil, errors.New("overflow pointer past page end")
	}
	out := make([]byte, 0, P)
	out = append(out, p[off:off+local]...)
	next := int(binary.BigEndian.Uint32(p[off+local : off+local+4]))
	remain := P - local
	guard := map[int]bool{}
	for remain > 0 && next != 0 {
		if guard[next] { // corrupt overflow cycle
			return nil, errors.New("overflow cycle")
		}
		guard[next] = true
		ov, _, err := db.page(next)
		if err != nil {
			return nil, err
		}
		next = int(binary.BigEndian.Uint32(ov[0:4]))
		chunk := db.usable - 4
		if chunk > remain {
			chunk = remain
		}
		if 4+chunk > len(ov) {
			return nil, errors.New("overflow chunk past page end")
		}
		out = append(out, ov[4:4+chunk]...)
		remain -= chunk
	}
	if remain != 0 {
		return nil, errors.New("overflow chain ended early")
	}
	return out, nil
}

// parseRecord turns a SQLite record (header + body) into column values.
func parseRecord(rec []byte) ([]any, error) {
	hdrLen, n := uvarint(rec)
	if n <= 0 || int(hdrLen) > len(rec) || hdrLen < 1 {
		return nil, errors.New("bad record header length")
	}
	var serials []uint64
	pos := n
	for pos < int(hdrLen) {
		s, m := uvarint(rec[pos:])
		if m <= 0 {
			return nil, errors.New("bad serial type")
		}
		serials = append(serials, s)
		pos += m
	}
	body := int(hdrLen)
	out := make([]any, 0, len(serials))
	for _, s := range serials {
		v, size, err := column(rec, body, s)
		if err != nil {
			return nil, err
		}
		out = append(out, v)
		body += size
	}
	return out, nil
}

// column decodes one value of serial type s at rec[at:].
func column(rec []byte, at int, s uint64) (any, int, error) {
	intbe := func(w int) (any, int, error) {
		if at+w > len(rec) {
			return nil, 0, errors.New("int past record end")
		}
		var v int64
		if rec[at]&0x80 != 0 { // sign-extend
			v = -1
		}
		for i := 0; i < w; i++ {
			v = v<<8 | int64(rec[at+i])
		}
		return v, w, nil
	}
	switch {
	case s == 0:
		return nil, 0, nil
	case s == 1:
		return intbe(1)
	case s == 2:
		return intbe(2)
	case s == 3:
		return intbe(3)
	case s == 4:
		return intbe(4)
	case s == 5:
		return intbe(6)
	case s == 6:
		return intbe(8)
	case s == 7:
		if at+8 > len(rec) {
			return nil, 0, errors.New("float past record end")
		}
		return nil, 8, nil // floats unused by the tables we read
	case s == 8:
		return int64(0), 0, nil
	case s == 9:
		return int64(1), 0, nil
	case s >= 12:
		length := int((s - 12) / 2) // even=BLOB, odd=TEXT; both are byte runs
		if at+length > len(rec) {
			return nil, 0, errors.New("blob/text past record end")
		}
		return string(rec[at : at+length]), length, nil
	default:
		return nil, 0, fmt.Errorf("reserved serial type %d", s)
	}
}

// uvarint reads a SQLite big-endian varint (1-9 bytes). Returns value and width.
func uvarint(b []byte) (uint64, int) {
	var v uint64
	for i := 0; i < 8; i++ {
		if i >= len(b) {
			return 0, 0
		}
		v = v<<7 | uint64(b[i]&0x7f)
		if b[i]&0x80 == 0 {
			return v, i + 1
		}
	}
	if len(b) < 9 {
		return 0, 0
	}
	return v<<8 | uint64(b[8]), 9
}

// sqliteFindTable scans sqlite_master (always root page 1) for a table's root page.
func (db *sqliteDB) sqliteFindTable(name string) (int, error) {
	rows, err := db.readTable(1)
	if err != nil {
		return 0, err
	}
	// sqlite_master columns: type, name, tbl_name, rootpage, sql
	for _, r := range rows {
		if len(r) < 4 {
			continue
		}
		t, _ := r[0].(string)
		nm, _ := r[1].(string)
		if t == "table" && nm == name {
			if rp, ok := r[3].(int64); ok {
				return int(rp), nil
			}
		}
	}
	return 0, fmt.Errorf("table %q not found", name)
}
