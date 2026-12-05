//go:build windows

package main

import "unsafe"

// maxMemoryMB: installed RAM minus room for Windows, for the memory slider.
func maxMemoryMB() int {
	var st struct {
		Length               uint32
		MemoryLoad           uint32
		TotalPhys, AvailPhys uint64
		TotalPageFile        uint64
		AvailPageFile        uint64
		TotalVirtual         uint64
		AvailVirtual         uint64
		AvailExtendedVirtual uint64
	}
	st.Length = uint32(unsafe.Sizeof(st))
	if r, _, _ := kernel32.NewProc("GlobalMemoryStatusEx").Call(uintptr(unsafe.Pointer(&st))); r == 0 || st.TotalPhys == 0 {
		return 16384
	}
	return memCap(int(st.TotalPhys >> 20))
}
