//go:build windows

package main

import "os/exec"

func lockWorkstation() error {
	return exec.Command("rundll32.exe", "user32.dll,LockWorkStation").Start()
}

func launchNotepad() error {
	return exec.Command("notepad.exe").Start()
}
