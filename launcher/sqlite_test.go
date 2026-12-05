package main

import (
	"encoding/binary"
	"testing"
)

func TestUvarint(t *testing.T) {
	cases := []struct {
		b []byte
		v uint64
		n int
	}{
		{[]byte{0x00}, 0, 1},
		{[]byte{0x7f}, 127, 1},
		{[]byte{0x81, 0x00}, 128, 2},
		{[]byte{0x82, 0x2c}, 300, 2},
		{[]byte{0xff, 0xff, 0xff, 0xff, 0xff, 0xff, 0xff, 0xff, 0xff}, ^uint64(0), 9},
	}
	for _, c := range cases {
		v, n := uvarint(c.b)
		if v != c.v || n != c.n {
			t.Errorf("uvarint(%x) = %d,%d want %d,%d", c.b, v, n, c.v, c.n)
		}
	}
	if _, n := uvarint([]byte{0x81}); n != 0 {
		t.Errorf("truncated varint should report n=0, got %d", n)
	}
}

// buildRecord encodes a SQLite record from TEXT/INTEGER columns, the way a row
// is laid out on disk, so parseRecord can be checked without a real database.
func buildRecord(cols []any) []byte {
	var serials []byte
	var body []byte
	for _, c := range cols {
		switch v := c.(type) {
		case string:
			serials = appendVarint(serials, uint64(len(v)*2+13))
			body = append(body, v...)
		case int64:
			serials = appendVarint(serials, 6)
			var buf [8]byte
			binary.BigEndian.PutUint64(buf[:], uint64(v))
			body = append(body, buf[:]...)
		}
	}
	hdrLen := len(serials) + 1 // assumes the length fits in one varint byte
	rec := append([]byte{byte(hdrLen)}, serials...)
	return append(rec, body...)
}

func appendVarint(b []byte, v uint64) []byte {
	if v < 0x80 {
		return append(b, byte(v))
	}
	return append(b, byte(v>>7)|0x80, byte(v&0x7f))
}

func TestParseRecord(t *testing.T) {
	cols := []any{"table", "minecraft_users", "minecraft_users", int64(2), "CREATE TABLE ..."}
	out, err := parseRecord(buildRecord(cols))
	if err != nil {
		t.Fatal(err)
	}
	if len(out) != 5 {
		t.Fatalf("got %d columns, want 5", len(out))
	}
	if out[0] != "table" || out[1] != "minecraft_users" {
		t.Errorf("text columns wrong: %v %v", out[0], out[1])
	}
	if out[3] != int64(2) {
		t.Errorf("rootpage = %v, want 2", out[3])
	}
}

func TestParseRecordRejectsTruncation(t *testing.T) {
	rec := buildRecord([]any{"hello", int64(5)})
	if _, err := parseRecord(rec[:len(rec)-3]); err == nil {
		t.Error("expected error on truncated record")
	}
}
