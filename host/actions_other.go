//go:build !windows

package main

import "fmt"

func lockWorkstation() error {
	return fmt.Errorf("locking is available only on Windows")
}

func launchNotepad() error {
	return fmt.Errorf("Notepad is available only on Windows")
}
